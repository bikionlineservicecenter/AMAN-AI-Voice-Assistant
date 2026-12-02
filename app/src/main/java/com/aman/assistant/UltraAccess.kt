package com.aman.assistant
import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.content.Intent
import android.os.Build
class UltraAccess:AccessibilityService(){
    companion object{@Volatile var instance:UltraAccess?=null}
    override fun onServiceConnected(){instance=this}
    override fun onAccessibilityEvent(event:AccessibilityEvent?){}
    override fun onInterrupt(){}
    override fun onDestroy(){instance=null;super.onDestroy()}
    fun launch(i:Intent):Boolean=try{startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));true}catch(e:Exception){false}
    fun back()=performGlobalAction(GLOBAL_ACTION_BACK)
    fun home()=performGlobalAction(GLOBAL_ACTION_HOME)
    fun lock()=if(Build.VERSION.SDK_INT>=28)performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)else false
    fun scroll(down:Boolean):Boolean{
        val r=rootInActiveWindow?:return false
        val q=java.util.ArrayDeque<AccessibilityNodeInfo>();q.add(r);var count=0
        while(q.isNotEmpty()&&count++<200){val n=q.remove();if(n.isScrollable&&n.performAction(if(down)AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))return true;for(i in 0 until n.childCount)n.getChild(i)?.let{q.add(it)}}
        return false
    }
}