import os, sqlite3, json, time, uuid, hashlib, secrets, base64
from pathlib import Path
from datetime import datetime, timezone
from contextlib import asynccontextmanager
from fastapi import FastAPI, HTTPException, Depends, Header, UploadFile, File, Request
from fastapi.responses import HTMLResponse, RedirectResponse, FileResponse
from fastapi.staticfiles import StaticFiles
from fastapi.security import HTTPBasic
from argon2 import PasswordHasher, exceptions as argon_exc
from itsdangerous import URLSafeTimedSerializer, BadSignature, SignatureExpired
from pydantic import BaseModel, Field

DATA=os.getenv("DATA_DIR","/data")
DB=os.getenv("DATABASE_PATH",f"{DATA}/sync.sqlite3")
USER=os.getenv("ADMIN_USERNAME",""); PASSWORD=os.getenv("ADMIN_PASSWORD",""); SECRET=os.getenv("SESSION_SECRET","")
TOKEN_HOURS=int(os.getenv("SESSION_HOURS","168"))
BLOB_DIR=Path(os.getenv("ATTACHMENT_DIR",f"{DATA}/attachments")); MAX_BLOB=int(os.getenv("MAX_ATTACHMENT_MB","100"))*1024*1024
ph=PasswordHasher(); signer=URLSafeTimedSerializer(SECRET,salt="site-diary-api-v1")
SCHEMA="""
CREATE TABLE IF NOT EXISTS users(username TEXT PRIMARY KEY,password_hash TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS records(user TEXT NOT NULL,collection TEXT NOT NULL,record_id TEXT NOT NULL,payload TEXT NOT NULL,revision INTEGER NOT NULL,updated_at REAL NOT NULL,deleted INTEGER NOT NULL DEFAULT 0,device_id TEXT,PRIMARY KEY(user,collection,record_id));
CREATE TABLE IF NOT EXISTS changes(cursor INTEGER PRIMARY KEY AUTOINCREMENT,user TEXT NOT NULL,collection TEXT NOT NULL,record_id TEXT NOT NULL,payload TEXT NOT NULL,revision INTEGER NOT NULL,updated_at REAL NOT NULL,deleted INTEGER NOT NULL,device_id TEXT);
CREATE INDEX IF NOT EXISTS changes_user_cursor ON changes(user,cursor);
CREATE TABLE IF NOT EXISTS conflicts(id INTEGER PRIMARY KEY AUTOINCREMENT,user TEXT,collection TEXT,record_id TEXT,client_revision INTEGER,server_revision INTEGER,client_payload TEXT,server_payload TEXT,created_at REAL,resolution TEXT);
CREATE TABLE IF NOT EXISTS devices(user TEXT,device_id TEXT,name TEXT,last_seen REAL,last_cursor INTEGER DEFAULT 0,status TEXT,PRIMARY KEY(user,device_id));
CREATE TABLE IF NOT EXISTS sync_runs(id TEXT PRIMARY KEY,user TEXT,device_id TEXT,started_at REAL,finished_at REAL,pushed INTEGER DEFAULT 0,pulled INTEGER DEFAULT 0,conflicts INTEGER DEFAULT 0,status TEXT,error TEXT);
CREATE TABLE IF NOT EXISTS idempotency(user TEXT,key TEXT,response TEXT,created_at REAL,PRIMARY KEY(user,key));
CREATE TABLE IF NOT EXISTS blobs(id TEXT PRIMARY KEY,user TEXT,filename TEXT,mime TEXT,sha256 TEXT,size INTEGER,path TEXT,created_at REAL);
CREATE TABLE IF NOT EXISTS server_meta(key TEXT PRIMARY KEY,value TEXT NOT NULL);
"""
ALLOWED={"projects","suppliers","resource_categories","resource_catalog","resources_master","journal_entries","resource_records","journal_attachments"}
class ClosingConnection(sqlite3.Connection):
    def __exit__(self, exc_type, exc, tb):
        try:
            return super().__exit__(exc_type, exc, tb)
        finally:
            self.close()

def conn():
    Path(DATA).mkdir(parents=True,exist_ok=True)
    c=sqlite3.connect(DB,timeout=30,factory=ClosingConnection); c.row_factory=sqlite3.Row
    c.execute("PRAGMA journal_mode=WAL"); c.execute("PRAGMA busy_timeout=30000"); return c
def init():
    if not USER.strip() or len(PASSWORD)<12 or len(SECRET)<32: raise RuntimeError("Set ADMIN_USERNAME, ADMIN_PASSWORD (12+ chars), SESSION_SECRET (32+ chars)")
    if MAX_BLOB < 1:
        raise RuntimeError("Invalid attachment size configuration")
    with conn() as c:
        c.executescript(SCHEMA)
        if not c.execute("SELECT 1 FROM server_meta WHERE key='server_id'").fetchone():
            c.execute("INSERT INTO server_meta(key,value) VALUES('server_id',?)",(str(uuid.uuid4()),))
        if not c.execute("SELECT 1 FROM users WHERE username=?",(USER,)).fetchone():
            c.execute("INSERT INTO users VALUES(?,?)",(USER,ph.hash(PASSWORD)))
        c.commit()
def token(user): return signer.dumps({"sub":user,"iat":int(time.time())})
def auth(req:Request):
    raw=req.cookies.get("sd_session") or req.headers.get("authorization","").removeprefix("Bearer ")
    if raw.startswith("Basic "):
        try:
            u,p=base64.b64decode(raw[6:]).decode().split(":",1)
            with conn() as c: row=c.execute("SELECT password_hash FROM users WHERE username=?",(u,)).fetchone()
            if row and ph.verify(row["password_hash"],p): return u
        except Exception: pass
    try: return signer.loads(raw,max_age=TOKEN_HOURS*3600)["sub"]
    except Exception: raise HTTPException(401,"Authentication required")
@asynccontextmanager
async def lifespan(app):
    init()
    yield
app=FastAPI(title="Site Diary Sync Hub",version="2.0.0",lifespan=lifespan)
app.mount("/static",StaticFiles(directory=str(Path(__file__).parent/"static")),name="static")
class Login(BaseModel): username:str; password:str
class Change(BaseModel):
    collection:str; id:str; base_revision:int=0; payload:dict=Field(default_factory=dict); deleted:bool=False
class Push(BaseModel): device_id:str; device_name:str="Android device"; changes:list[Change]=Field(default_factory=list)
@app.get("/health")
def health():
    try:
        with conn() as c:c.execute("SELECT 1")
        return {"status":"ok"}
    except Exception:raise HTTPException(503,"not_ready")
@app.get("/login",response_class=HTMLResponse)
def login_page():return (Path(__file__).parent/"static/login.html").read_text()
@app.post("/auth/login")
def login(b:Login,req:Request):
    with conn() as c:r=c.execute("SELECT password_hash FROM users WHERE username=?",(b.username,)).fetchone()
    if not r:raise HTTPException(401,"Invalid credentials")
    try: ok=ph.verify(r["password_hash"],b.password)
    except Exception:ok=False
    if not ok:raise HTTPException(401,"Invalid credentials")
    from fastapi.responses import JSONResponse
    res=JSONResponse({"ok":True,"username":b.username});res.set_cookie("sd_session",token(b.username),httponly=True,secure=True,samesite="strict",max_age=TOKEN_HOURS*3600);return res
@app.post("/auth/logout")
def logout(user:str=Depends(auth)):
    from fastapi.responses import JSONResponse
    r=JSONResponse({"ok":True});r.delete_cookie("sd_session");return r
@app.get("/",response_class=HTMLResponse)
def home(user:str=Depends(auth)):return (Path(__file__).parent/"static/index.html").read_text()
@app.get("/api/me")
def me(user:str=Depends(auth)):return {"username":user}
@app.post("/api/sync/push")
def push(b:Push,request:Request,user:str=Depends(auth),idem:str=Header(...,alias="Idempotency-Key")):
    if len(idem)>160:raise HTTPException(400,"Invalid idempotency key")
    now=time.time(); accepted=[]; conflicts=0; conflict_items=[]; pushed=0; run=str(uuid.uuid4())
    with conn() as c:
        c.execute("BEGIN IMMEDIATE")
        cached=c.execute("SELECT response FROM idempotency WHERE user=? AND key=?",(user,idem)).fetchone()
        if cached:return json.loads(cached["response"])
        c.execute("INSERT INTO devices(user,device_id,name,last_seen,status) VALUES(?,?,?,?,?) ON CONFLICT(user,device_id) DO UPDATE SET name=excluded.name,last_seen=excluded.last_seen,status='syncing'",(user,b.device_id,b.device_name,now,"syncing"))
        c.execute("INSERT INTO sync_runs VALUES(?,?,?,?,?,?,?,?,?,?)",(run,user,b.device_id,now,None,0,0,0,"syncing",None))
        for x in b.changes:
            if x.collection not in ALLOWED:continue
            old=c.execute("SELECT * FROM records WHERE user=? AND collection=? AND record_id=?",(user,x.collection,x.id)).fetchone()
            rev=old["revision"] if old else 0
            if x.base_revision!=rev:
                c.execute("INSERT INTO conflicts(user,collection,record_id,client_revision,server_revision,client_payload,server_payload,created_at,resolution) VALUES(?,?,?,?,?,?,?,?,?)",(user,x.collection,x.id,x.base_revision,rev,json.dumps(x.payload),old["payload"] if old else "{}",now,"server_wins"))
                conflicts+=1; conflict_items.append({"collection":x.collection,"id":x.id,"server_revision":rev,"server_payload":json.loads(old["payload"]) if old else None,"client_payload":x.payload}); continue
            newrev=rev+1; payload=json.dumps(x.payload,separators=(",",":"),ensure_ascii=False)
            c.execute("INSERT INTO records VALUES(?,?,?,?,?,?,?,?) ON CONFLICT(user,collection,record_id) DO UPDATE SET payload=excluded.payload,revision=excluded.revision,updated_at=excluded.updated_at,deleted=excluded.deleted,device_id=excluded.device_id",(user,x.collection,x.id,payload,newrev,now,int(x.deleted),b.device_id))
            c.execute("INSERT INTO changes(user,collection,record_id,payload,revision,updated_at,deleted,device_id) VALUES(?,?,?,?,?,?,?,?)",(user,x.collection,x.id,payload,newrev,now,int(x.deleted),b.device_id))
            accepted.append({"collection":x.collection,"id":x.id,"revision":newrev});pushed+=1
        c.execute("UPDATE sync_runs SET finished_at=?,pushed=?,conflicts=?,status=? WHERE id=?",(time.time(),pushed,conflicts,"conflict" if conflicts else "success",run))
        c.execute("UPDATE devices SET last_seen=?,status=? WHERE user=? AND device_id=?",(time.time(),"conflict" if conflicts else "up-to-date",user,b.device_id))
        response={"run_id":run,"accepted":accepted,"conflicts":conflicts,"conflict_items":conflict_items,"pushed":pushed}
        c.execute("INSERT INTO idempotency VALUES(?,?,?,?)",(user,idem,json.dumps(response),now));c.commit()
        return response
@app.post("/api/sync/import")
def initial_import(b:Push, user:str=Depends(auth)):
    """Idempotent first-device import: insert missing IDs, skip identical IDs, never overwrite existing server records."""
    now=time.time(); accepted=[]; skipped=[]; conflict_items=[]; run=str(uuid.uuid4())
    with conn() as c:
        c.execute("BEGIN IMMEDIATE")
        c.execute("INSERT INTO devices(user,device_id,name,last_seen,status) VALUES(?,?,?,?,?) ON CONFLICT(user,device_id) DO UPDATE SET name=excluded.name,last_seen=excluded.last_seen,status='importing'",(user,b.device_id,b.device_name,now,"importing"))
        c.execute("INSERT INTO sync_runs VALUES(?,?,?,?,?,?,?,?,?,?)",(run,user,b.device_id,now,None,0,0,0,"importing",None))
        for x in b.changes:
            if x.collection not in ALLOWED: continue
            payload=json.dumps(x.payload,separators=(",",":"),ensure_ascii=False)
            old=c.execute("SELECT payload,revision,deleted FROM records WHERE user=? AND collection=? AND record_id=?",(user,x.collection,x.id)).fetchone()
            if old:
                same=(json.loads(old["payload"] or "{}") == x.payload and bool(old["deleted"]) == bool(x.deleted))
                if same:
                    skipped.append({"collection":x.collection,"id":x.id,"revision":old["revision"]})
                else:
                    conflict_items.append({"collection":x.collection,"id":x.id,"server_revision":old["revision"],"server_payload":json.loads(old["payload"] or "{}"),"client_payload":x.payload})
                continue
            c.execute("INSERT INTO records VALUES(?,?,?,?,?,?,?,?)",(user,x.collection,x.id,payload,1,now,int(x.deleted),b.device_id))
            c.execute("INSERT INTO changes(user,collection,record_id,payload,revision,updated_at,deleted,device_id) VALUES(?,?,?,?,?,?,?,?)",(user,x.collection,x.id,payload,1,now,int(x.deleted),b.device_id))
            accepted.append({"collection":x.collection,"id":x.id,"revision":1})
        conflicts=len(conflict_items)
        c.execute("UPDATE sync_runs SET finished_at=?,pushed=?,conflicts=?,status=? WHERE id=?",(time.time(),len(accepted),conflicts,"conflict" if conflicts else "success",run))
        c.execute("UPDATE devices SET last_seen=?,status=? WHERE user=? AND device_id=?",(time.time(),"conflict" if conflicts else "up-to-date",user,b.device_id))
        c.commit()
    return {"run_id":run,"accepted":accepted,"skipped":skipped,"conflicts":conflicts,"conflict_items":conflict_items,"pushed":len(accepted)}

@app.get("/api/sync/pull")
def pull(cursor:int=0,limit:int=500,user:str=Depends(auth),device_id:str=""):
    limit=max(1,min(limit,2000))
    with conn() as c:
        rows=c.execute("SELECT * FROM changes WHERE user=? AND cursor>? ORDER BY cursor LIMIT ?",(user,cursor,limit)).fetchall()
        changes=[{"cursor":r["cursor"],"collection":r["collection"],"id":r["record_id"],"revision":r["revision"],"payload":json.loads(r["payload"]),"deleted":bool(r["deleted"]),"updated_at":r["updated_at"],"origin_device":r["device_id"]} for r in rows]
        nextc=rows[-1]["cursor"] if rows else cursor
        if device_id:
            c.execute("UPDATE devices SET last_seen=?,last_cursor=?,status='up-to-date' WHERE user=? AND device_id=?",(time.time(),nextc,user,device_id))
            latest=c.execute("SELECT id FROM sync_runs WHERE user=? AND device_id=? ORDER BY started_at DESC LIMIT 1",(user,device_id)).fetchone()
            if latest:c.execute("UPDATE sync_runs SET pulled=pulled+? WHERE id=?",(len(changes),latest["id"]))
        c.commit()
        return {"changes":changes,"next_cursor":nextc,"has_more":len(rows)==limit}
@app.post("/api/attachments")
async def upload(file:UploadFile=File(...),user:str=Depends(auth)):
    data=await file.read(MAX_BLOB+1)
    if not data or len(data)>MAX_BLOB:raise HTTPException(413,"Invalid attachment size")
    digest=hashlib.sha256(data).hexdigest()
    with conn() as c:
        existing=c.execute("SELECT id,filename,size FROM blobs WHERE user=? AND sha256=?",(user,digest)).fetchone()
        if existing:return {"blob_id":existing["id"],"filename":existing["filename"],"sha256":digest,"size":existing["size"]}
        blobid=str(uuid.uuid4());folder=BLOB_DIR/user;folder.mkdir(parents=True,exist_ok=True);path=folder/blobid
        path.write_bytes(data)
        c.execute("INSERT INTO blobs VALUES(?,?,?,?,?,?,?,?)",(blobid,user,Path(file.filename or "attachment").name,file.content_type or "application/octet-stream",digest,len(data),str(path),time.time()));c.commit()
    return {"blob_id":blobid,"filename":Path(file.filename or "attachment").name,"sha256":digest,"size":len(data)}
@app.get("/api/attachments/{blob_id}")
def download(blob_id:str,user:str=Depends(auth)):
    with conn() as c:r=c.execute("SELECT * FROM blobs WHERE id=? AND user=?",(blob_id,user)).fetchone()
    if not r:raise HTTPException(404,"Attachment not found")
    return FileResponse(r["path"],media_type=r["mime"],filename=r["filename"],headers={"X-Content-SHA256":r["sha256"]})
@app.get("/api/sync/status")
def status(user:str=Depends(auth)):
    with conn() as c:
        devices=[dict(r) for r in c.execute("SELECT device_id,name,last_seen,last_cursor,status FROM devices WHERE user=? ORDER BY last_seen DESC",(user,))]
        runs=[dict(r) for r in c.execute("SELECT id,device_id,started_at,finished_at,pushed,pulled,conflicts,status,error FROM sync_runs WHERE user=? ORDER BY started_at DESC LIMIT 40",(user,))]
        conflicts=[dict(r) for r in c.execute("SELECT id,collection,record_id,client_revision,server_revision,created_at,resolution FROM conflicts WHERE user=? ORDER BY created_at DESC LIMIT 40",(user,))]
        counts={r["collection"]:r["n"] for r in c.execute("SELECT collection,COUNT(*) n FROM records WHERE user=? AND deleted=0 GROUP BY collection",(user,))}
        blobs=c.execute("SELECT COUNT(*) n,COALESCE(SUM(size),0) bytes FROM blobs WHERE user=?",(user,)).fetchone()
        server_id=c.execute("SELECT value FROM server_meta WHERE key='server_id'").fetchone()["value"]
    return {"server_id":server_id,"devices":devices,"runs":runs,"conflicts":conflicts,"counts":counts,"attachments":{"count":blobs["n"],"bytes":blobs["bytes"]}}


@app.get("/api/data")
def read_only_data(
    q: str = "",
    project_id: str = "",
    category: str = "",
    supplier: str = "",
    limit: int = 500,
    user: str = Depends(auth)
):
    """Read-only, searchable view of the synced Site Diary records."""
    limit = max(1, min(limit, 1000))
    with conn() as c:
        rows = c.execute(
            "SELECT collection,record_id,payload,updated_at FROM records "
            "WHERE user=? AND deleted=0 AND collection IN "
            "('projects','suppliers','resource_categories','resource_catalog','journal_entries','resource_records','journal_attachments')",
            (user,)
        ).fetchall()

    collections = {}
    for row in rows:
        try:
            payload = json.loads(row["payload"])
        except (TypeError, json.JSONDecodeError):
            continue
        payload.setdefault("id", row["record_id"])
        payload["_updated_at"] = row["updated_at"]
        collections.setdefault(row["collection"], []).append(payload)

    projects = collections.get("projects", [])
    project_names = {str(p.get("id", "")): p.get("name", "Untitled project") for p in projects}
    journals = collections.get("journal_entries", [])
    resources = collections.get("resource_records", [])
    attachments = collections.get("journal_attachments", [])
    resources_by_entry = {}
    for item in resources:
        resources_by_entry.setdefault(str(item.get("entry_id", "")), []).append(item)
    attachments_by_entry = {}
    for item in attachments:
        attachments_by_entry.setdefault(str(item.get("entry_id", "")), []).append({
            "id": item.get("id"), "display_name": item.get("display_name", "Attachment"),
            "mime_type": item.get("mime_type", "")
        })

    needle = q.strip().casefold()
    category_filter = category.strip().casefold()
    supplier_filter = supplier.strip().casefold()
    output = []
    for journal in journals:
        pid = str(journal.get("project_id", ""))
        if project_id and pid != project_id:
            continue
        lines = resources_by_entry.get(str(journal.get("id", "")), [])
        if category_filter:
            lines = [r for r in lines if str(r.get("category", "")).casefold() == category_filter]
        if supplier_filter:
            lines = [r for r in lines if str(r.get("supplier", "")).casefold() == supplier_filter]
        haystack = " ".join(str(v or "") for v in [
            journal.get("entry_date"), journal.get("description"), project_names.get(pid, "")
        ] + [v for r in lines for v in (
            r.get("category"), r.get("resource_name"), r.get("supplier"), r.get("unit"),
            r.get("quantity"), r.get("amount")
        )]).casefold()
        if needle and needle not in haystack:
            continue
        if (category_filter or supplier_filter) and not lines:
            continue
        output.append({
            "id": journal.get("id"), "project_id": pid,
            "project_name": project_names.get(pid, "Unknown project"),
            "date": journal.get("entry_date", ""), "description": journal.get("description", ""),
            "resources": lines, "attachments": attachments_by_entry.get(str(journal.get("id", "")), []),
            "updated_at": journal.get("_updated_at")
        })
    output.sort(key=lambda x: (str(x["date"]), float(x.get("updated_at") or 0)), reverse=True)
    total = len(output)
    output = output[:limit]

    category_totals = {}
    supplier_totals = {}
    resource_totals = {}
    for journal in output:
        for item in journal["resources"]:
            cat = str(item.get("category") or "Uncategorised")
            sup = str(item.get("supplier") or "No supplier")
            name = str(item.get("resource_name") or "Unnamed resource")
            unit = str(item.get("unit") or "")
            qty = float(item.get("quantity") or 0)
            amount = item.get("amount")
            key = (name.casefold(), unit)
            r = resource_totals.setdefault(key, {"name": name, "unit": unit, "quantity": 0, "records": 0, "amount": 0, "amount_records": 0})
            r["quantity"] += qty; r["records"] += 1
            if amount is not None:
                r["amount"] += float(amount); r["amount_records"] += 1
            citem = category_totals.setdefault(cat, {"name": cat, "quantity": 0, "records": 0, "amount": 0})
            citem["quantity"] += qty; citem["records"] += 1
            if amount is not None: citem["amount"] += float(amount)
            if str(item.get("supplier") or "").strip():
                sitem = supplier_totals.setdefault(sup, {"name": sup, "quantity": 0, "records": 0, "amount": 0, "materials": set()})
                sitem["quantity"] += qty; sitem["records"] += 1; sitem["materials"].add(name)
                if amount is not None: sitem["amount"] += float(amount)

    for item in supplier_totals.values():
        item["materials"] = len(item["materials"])
    return {
        "projects": [{"id": p.get("id"), "name": p.get("name", "Untitled project")} for p in projects],
        "journals": output, "total_journals": total,
        "categories": sorted(category_totals.values(), key=lambda x: x["name"].casefold()),
        "suppliers": sorted(supplier_totals.values(), key=lambda x: x["name"].casefold()),
        "resources": sorted(resource_totals.values(), key=lambda x: x["name"].casefold()),
        "read_only": True
    }

@app.post("/api/sync/run")
def manual_sync(user:str=Depends(auth)):return {"ok":True,"message":"Android devices sync when online; this endpoint reports server readiness."}
