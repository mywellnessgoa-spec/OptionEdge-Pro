package com.optionedge.pro
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject
object SessionVault {
 private const val alias="optionedge.dhan.session.v1"
 private fun key():SecretKey {
 val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
 return ks.getKey(alias,null) as? SecretKey ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())}.generateKey()
 }
 private fun prefs(c:Context)=c.getSharedPreferences("encrypted_dhan_sessions",Context.MODE_PRIVATE)
 fun clear(c:Context,slot:String){prefs(c).edit().remove(slot).apply()}
 fun save(c:Context,slot:String,id:String,token:String):Boolean=runCatching{
 val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());cipher.updateAAD(slot.toByteArray())
 val data=cipher.doFinal(JSONObject().put("id",id).put("token",token).toString().toByteArray())
 prefs(c).edit().putString(slot,Base64.encodeToString(cipher.iv,Base64.NO_WRAP)+":"+Base64.encodeToString(data,Base64.NO_WRAP)).commit()
 }.getOrDefault(false)
 fun load(c:Context,slot:String):Pair<String,String> = runCatching{
 val raw=prefs(c).getString(slot,null)?:return "" to ""
 val a=raw.split(":");val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,Base64.decode(a[0],Base64.NO_WRAP)));cipher.updateAAD(slot.toByteArray())
 val j=JSONObject(String(cipher.doFinal(Base64.decode(a[1],Base64.NO_WRAP)),Charsets.UTF_8));j.getString("id") to j.getString("token")
 }.getOrElse{clear(c,slot);"" to ""}
 fun invalid(e:Exception)=e.message=="HTTP 401"
}
