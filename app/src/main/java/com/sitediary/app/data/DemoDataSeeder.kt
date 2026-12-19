package com.sitediary.app.data

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate

/**
 * Seeds realistic sample construction projects, suppliers, journals, and resources
 * once on an empty database so every screen, chart, report, and search flow can be tested immediately.
 */
object DemoDataSeeder {
    private const val PREF_DEMO_SEEDED = "demo_data_seeded_v1"

    fun seedIfEmpty(context: Context, db: SiteDatabase, prefs: SharedPreferences) {
        if (prefs.getBoolean(PREF_DEMO_SEEDED, false)) return

        val existingEntries = db.readableDatabase
            .rawQuery("SELECT COUNT(*) FROM journal_entries", null)
            .use { if (it.moveToFirst()) it.getInt(0) else 0 }
        if (existingEntries > 0) {
            prefs.edit().putBoolean(PREF_DEMO_SEEDED, true).apply()
            return
        }

        val today = LocalDate.now()
        fun daysAgo(days: Long): String = today.minusDays(days).toString()

        // Suppliers with contact details
        db.saveSupplierContact("Shree Cement Traders", "+91 98230 44120", "OPC 53 & PPC cement bulk supply, next-day delivery")
        db.saveSupplierContact("Apex Steel & Rebar", "+91 98450 77210", "TMT Fe-550D bars, binding wire & stirrups")
        db.saveSupplierContact("Metro Aggregates", "+91 97640 31805", "Crushed sand (M-Sand), 20mm & 12mm aggregate")
        db.saveSupplierContact("Kiran Electricals", "+91 99100 52488", "Conduits, copper wiring, DB boxes & switchgear")
        db.saveSupplierContact("BuildRight Labour Co.", "+91 98201 66340", "Skilled masons, bar-benders & shuttering crew")

        // Project 1: repurpose untouched default project if present, otherwise create it
        val defaultProject = db.projects(includeArchived = true).firstOrNull { it.id == "default-project" }
        val riversideId = if (defaultProject != null) {
            db.updateProject(
                "default-project",
                "Riverside Apartments",
                "G+6 residential tower — RCC frame, masonry & finishing",
                "Plot 14, Riverfront Rd, Pune"
            )
            "default-project"
        } else {
            db.createProject(
                "Riverside Apartments",
                "G+6 residential tower — RCC frame, masonry & finishing",
                "Plot 14, Riverfront Rd, Pune"
            )
        }

        // Categories for Riverside Apartments
        listOf("Materials", "Steel & Rebar", "Aggregates", "Labour", "Equipment", "Electrical")
            .forEach { db.ensureCategory(riversideId, it) }

        // Today — primary showcase entries
        val rToday1 = db.saveEntry(
            riversideId,
            daysAgo(0),
            "3rd floor slab casting completed in Bay A & B. Vibrator curing active; 18-member crew on shift."
        )
        db.addResource(rToday1, "Materials", "Cement (OPC 53)", 65.0, "Bags", "Shree Cement Traders", 26650.0, null)
        db.addResource(rToday1, "Aggregates", "Crushed Sand (M-Sand)", 180.0, "CFT", "Metro Aggregates", 11700.0, null)
        db.addResource(rToday1, "Aggregates", "20mm Aggregate", 120.0, "CFT", "Metro Aggregates", 8400.0, null)
        db.addResource(rToday1, "Labour", "Mason & Helper Crew", 18.0, "Days", "BuildRight Labour Co.", 16200.0, null)

        val rToday2 = db.saveEntry(
            riversideId,
            daysAgo(0),
            "Steel inspection cleared for 4th floor column starters; extra binding wire received at gate."
        )
        db.addResource(rToday2, "Steel & Rebar", "TMT Bar 12mm", 450.0, "kg", "Apex Steel & Rebar", 30600.0, null)
        db.addResource(rToday2, "Steel & Rebar", "Binding Wire", 25.0, "kg", "Apex Steel & Rebar", 2150.0, null)
        db.addResource(rToday2, "Equipment", "Concrete Vibrator Rent", 2.0, "Days", "", 1800.0, null)

        // Yesterday
        val rYesterday = db.saveEntry(
            riversideId,
            daysAgo(1),
            "Shuttering alignment verified for Bay B beam soffits. Electrical slab conduits laid before pour."
        )
        db.addResource(rYesterday, "Electrical", "PVC Conduit 25mm", 80.0, "m", "Kiran Electricals", 5200.0, null)
        db.addResource(rYesterday, "Labour", "Bar Bender Crew", 8.0, "Days", "BuildRight Labour Co.", 7600.0, null)
        db.addResource(rYesterday, "Equipment", "Bar Cutting Machine Rent", 1.0, "Days", "", 1200.0, null)

        // 3 days ago
        val r3 = db.saveEntry(
            riversideId,
            daysAgo(3),
            "2nd floor external AAC block masonry completed along east facade. First-coat curing scheduled."
        )
        db.addResource(r3, "Materials", "Cement (PPC)", 40.0, "Bags", "Shree Cement Traders", 15600.0, null)
        db.addResource(r3, "Materials", "AAC Blocks 6-inch", 420.0, "Nos", "Shree Cement Traders", 24360.0, null)
        db.addResource(r3, "Aggregates", "Plaster Sand", 90.0, "CFT", "Metro Aggregates", 6300.0, null)

        // 6 days ago (this/last week boundary)
        val r6 = db.saveEntry(
            riversideId,
            daysAgo(6),
            "Received TMT 16mm & 12mm steel bundle lot #04. Weighbridge slip verified against PO."
        )
        db.addResource(r6, "Steel & Rebar", "TMT Bar 16mm", 1200.0, "kg", "Apex Steel & Rebar", 80400.0, null)
        db.addResource(r6, "Steel & Rebar", "TMT Bar 12mm", 800.0, "kg", "Apex Steel & Rebar", 54400.0, null)
        db.addResource(r6, "Labour", "Unloading Helpers", 6.0, "Days", "BuildRight Labour Co.", 3900.0, null)

        // 14 days ago (2 weeks ago)
        val r14 = db.saveEntry(
            riversideId,
            daysAgo(14),
            "2nd floor slab pour completed smoothly; slump test 100mm recorded on site log."
        )
        db.addResource(r14, "Materials", "Cement (OPC 53)", 110.0, "Bags", "Shree Cement Traders", 45100.0, null)
        db.addResource(r14, "Aggregates", "Crushed Sand (M-Sand)", 260.0, "CFT", "Metro Aggregates", 16900.0, null)
        db.addResource(r14, "Aggregates", "20mm Aggregate", 180.0, "CFT", "Metro Aggregates", 12600.0, null)

        // ~35 days ago (previous month — populates monthly trends!)
        val r35 = db.saveEntry(
            riversideId,
            daysAgo(35),
            "1st floor column concreting and staircase flight formwork finished."
        )
        db.addResource(r35, "Materials", "Cement (OPC 53)", 95.0, "Bags", "Shree Cement Traders", 38000.0, null)
        db.addResource(r35, "Steel & Rebar", "TMT Bar 12mm", 620.0, "kg", "Apex Steel & Rebar", 41540.0, null)
        db.addResource(r35, "Labour", "Mason & Helper Crew", 14.0, "Days", "BuildRight Labour Co.", 12600.0, null)

        // ~65 days ago (2 months ago — gives multi-month trend bars!)
        val r65 = db.saveEntry(
            riversideId,
            daysAgo(65),
            "Plinth beam casting & anti-termite soil treatment inspected by structural consultant."
        )
        db.addResource(r65, "Materials", "Cement (OPC 53)", 140.0, "Bags", "Shree Cement Traders", 56000.0, null)
        db.addResource(r65, "Steel & Rebar", "TMT Bar 16mm", 950.0, "kg", "Apex Steel & Rebar", 62700.0, null)
        db.addResource(r65, "Aggregates", "Crushed Sand (M-Sand)", 300.0, "CFT", "Metro Aggregates", 19200.0, null)

        // Project 2: Oakwood Commercial Plaza (tests project switching & multi-project search!)
        val oakwoodId = db.createProject(
            "Oakwood Commercial Plaza",
            "3-floor retail & office annex interior fit-out",
            "Sector 8, MG Road, Bengaluru"
        )
        listOf("Materials", "Electrical", "Labour", "Finishing").forEach { db.ensureCategory(oakwoodId, it) }

        val oToday = db.saveEntry(
            oakwoodId,
            daysAgo(0),
            "Ground floor lobby conduit chasing and main distribution board mounting started."
        )
        db.addResource(oToday, "Electrical", "Copper Wire 2.5 sq mm", 12.0, "Rolls", "Kiran Electricals", 22800.0, null)
        db.addResource(oToday, "Electrical", "12-Way DB Box", 3.0, "Nos", "Kiran Electricals", 14400.0, null)
        db.addResource(oToday, "Labour", "Electrician Team", 4.0, "Days", "BuildRight Labour Co.", 4800.0, null)

        val o4 = db.saveEntry(
            oakwoodId,
            daysAgo(4),
            "Interior partition plastering and primer preparation on 1st floor east wing."
        )
        db.addResource(o4, "Materials", "Cement (PPC)", 35.0, "Bags", "Shree Cement Traders", 13650.0, null)
        db.addResource(o4, "Finishing", "Wall Putty 40kg", 22.0, "Bags", "Shree Cement Traders", 18700.0, null)

        prefs.edit()
            .putBoolean(PREF_DEMO_SEEDED, true)
            .putString("active_project_id", riversideId)
            .apply()
    }
}
