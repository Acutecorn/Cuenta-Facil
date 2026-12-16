package com.cuentafacil

import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

internal object DriveBackup {
    private const val scope = "https://www.googleapis.com/auth/drive.appdata"
    private const val base = "https://www.googleapis.com/drive/v3/files"
    private const val upload = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id"
    fun request() = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(scope))).build()

    // Never persist access tokens. A new token is obtained from Play services when needed.
    fun token(context: Context): String {
        val result = Tasks.await(Identity.getAuthorizationClient(context).authorize(request()), 25, TimeUnit.SECONDS)
        if(result.hasResolution()) throw DriveAuthorizationRequired()
        return result.accessToken ?: throw DriveAuthorizationRequired()
    }
    private fun call(token: String, url: String, method: String = "GET", body: ByteArray? = null, type: String? = null): ByteArray {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.setRequestProperty("Authorization","Bearer $token")
            if(body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type",type ?: "application/json")
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            if(code == 401) throw DriveAuthorizationRequired()
            if(code !in 200..299) throw java.io.IOException("Drive HTTP $code")
            return connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while(true) {
                    val n = input.read(buffer)
                    if(n < 0) break
                    require(output.size()+n <= BackupCodec.MAX_BYTES)
                    output.write(buffer,0,n)
                }
                output.toByteArray()
            }
        } finally { connection.disconnect() }
    }
    private fun encode(s: String) = URLEncoder.encode(s,"UTF-8")
    private data class CloudFile(val id: String,val name: String)
    private fun list(token: String): List<CloudFile> {
        val out = mutableListOf<CloudFile>()
        var page: String? = null
        do {
            val url = base+"?spaces=appDataFolder&pageSize=100&fields="+encode("nextPageToken,files(id,name,createdTime)")+"&orderBy="+encode("createdTime desc")+"&q="+encode("trashed = false")+(page?.let { "&pageToken="+encode(it) } ?: "")
            val json = JSONObject(call(token,url).toString(Charsets.UTF_8))
            val files = json.getJSONArray("files")
            for(i in 0 until files.length()) {
                val f = files.getJSONObject(i)
                val name = f.getString("name")
                if(name.startsWith("cuenta-facil-cloud-") && name.endsWith(".json")) out.add(CloudFile(f.getString("id"),name))
            }
            page = json.optString("nextPageToken").takeIf { it.isNotBlank() }
        } while(page != null)
        return out
    }
    fun discover(token: String): List<BackupPreview> = list(token).take(30).mapNotNull { f ->
        val bytes = call(token,base+"/"+encode(f.id)+"?alt=media")
        runCatching { BackupCodec.decode(bytes) }.getOrNull()
    }.sortedByDescending { it.createdAt }

    fun save(token: String, rows: List<Expense>) {
        // A new immutable snapshot avoids overwriting the last valid copy on a failed upload.
        val bytes = BackupCodec.encode(rows)
        val name = "cuenta-facil-cloud-"+System.currentTimeMillis()+"-"+UUID.randomUUID()+".json"
        val metadata = JSONObject().put("name",name).put("parents",org.json.JSONArray().put("appDataFolder")).put("mimeType","application/json")
        val boundary = "cuentafacil-"+UUID.randomUUID()
        val prefix = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n--$boundary\r\nContent-Type: application/json\r\n\r\n"
        val body = prefix.toByteArray(Charsets.UTF_8)+bytes+"\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val id = JSONObject(call(token,upload,"POST",body,"multipart/related; boundary=$boundary").toString(Charsets.UTF_8)).getString("id")
        check(BackupCodec.decode(call(token,base+"/"+encode(id)+"?alt=media")).expenses == rows)
        // Retention is intentionally non-destructive in this first implementation.
    }
}
internal class DriveAuthorizationRequired: Exception()
