package com.aman.assistant
import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.Locale
class UltraMessages:NotificationListenerService(){
    companion object{private var recent:String?=null;fun latest()=recent}
    private val seen=LinkedHashMap<String,Long>()
    override fun onNotificationPosted(s:StatusBarNotification?){
        if(s==null||s.packageName !in listOf("com.whatsapp","com.whatsapp.w4b"))return
        val n=s.notification
        if(n.flags and Notification.FLAG_GROUP_SUMMARY!=0)return
        val e=n.extras
        val title=e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body=e.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if(body.isBlank()||e.getBoolean("android.isGroupConversation",false)||title.contains("@")||title.contains(":"))return
        val q=body.lowercase(Locale.ROOT)
        if(listOf("otp","password","pin","upi","bank","payment","money","টাকা","পেমেন্ট","পাসওয়ার্ড","भुगतान","पैसे").any{q.contains(it)}||Regex("\\b[0-9]{4,}\\b").containsMatchIn(q))return
        recent=title.take(60)+": "+body.take(400)
        if(s.packageName!="com.whatsapp.w4b"||!getSharedPreferences("ultra",MODE_PRIVATE).getBoolean("auto",false))return
        val reply=when{
            listOf("pan card","প্যান কার্ড","पैन कार्ड").any{q.contains(it)}->"BIKI ONLINE SERVICE CENTER: PAN card application service is available. Please contact the shop for details. — AMAN automated reply"
            listOf("ticket booking","টিকিট বুকিং","टिकट बुकिंग").any{q.contains(it)}->"BIKI ONLINE SERVICE CENTER: Travel ticket booking service is available. Please share your requirements with the shop. — AMAN automated reply"
            listOf("address","দোকান কোথায়","ঠিকানা","पता").any{q.contains(it)}->"BIKI ONLINE SERVICE CENTER, Galimpur Bazar, Chanchal, Malda. — AMAN automated reply"
            else->return
        }
        val key=s.key+"|"+body;val now=System.currentTimeMillis()
        if(seen.containsKey(key))return
        val action=n.actions?.firstOrNull{a->a.remoteInputs?.any{it.allowFreeFormInput}==true}?:return
        val ri=action.remoteInputs.filter{it.allowFreeFormInput}.toTypedArray()
        if(ri.isEmpty())return
        try{val i=Intent();val b=Bundle();ri.forEach{b.putCharSequence(it.resultKey,reply)};RemoteInput.addResultsToIntent(ri,i,b);action.actionIntent.send(this,0,i);seen[key]=now;if(seen.size>200)seen.remove(seen.keys.first())}catch(e:Exception){}
    }
}