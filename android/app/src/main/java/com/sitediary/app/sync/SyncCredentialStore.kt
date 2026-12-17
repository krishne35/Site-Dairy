package com.sitediary.app.sync

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class SyncCredentials(val serverUrl:String,val username:String,val password:String)

object SyncCredentialStore {
    private fun prefs(context:Context) : android.content.SharedPreferences {
        val key=MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        return EncryptedSharedPreferences.create(context,"site_diary_sync_secure",key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    }
    fun read(context:Context):SyncCredentials {
        val p=prefs(context)
        return SyncCredentials(p.getString("url","") ?: "",p.getString("username","") ?: "",p.getString("password","") ?: "")
    }
    fun save(context:Context,url:String,username:String,password:String) {
        prefs(context).edit().putString("url",url.trim()).putString("username",username.trim()).putString("password",password).apply()
    }
    fun clear(context:Context) {
        prefs(context).edit().clear().apply()
    }
}

