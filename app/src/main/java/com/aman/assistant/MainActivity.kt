package com.aman.assistant

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import android.net.Uri
import kotlin.math.*

class MainActivity: Activity(){
    private val cyan=Color.rgb(61,220,255)
    private val navy=Color.rgb(3,11,24)
    private lateinit var status:TextView
    private lateinit var last:TextView
    private lateinit var setup:LinearLayout
    private val prefs by lazy{getSharedPreferences("ultra",MODE_PRIVATE)}
    private val handler=Handler(Looper.getMainLooper())
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun label(s:String,n:Float=14f,c:Int=Color.WHITE)=TextView(this).apply{text=s;textSize=n;setTextColor(c);gravity=Gravity.CENTER;setPadding(dp(8),dp(8),dp(8),dp(8))}
    private fun button(s:String,f:()->Unit)=Button(this).apply{text=s;isAllCaps=false;setOnClickListener{f()}}
    override fun onCreate(b:Bundle?){
        super.onCreate(b)
        window.statusBarColor=navy;window.navigationBarColor=navy
        val scroll=ScrollView(this).apply{setBackgroundColor(navy);isFillViewport=true}
        val col=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(16),dp(16),dp(24))}
        scroll.addView(col)
        scroll.setOnApplyWindowInsetsListener{v,i->if(Build.VERSION.SDK_INT>=30){val b=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(0,b.top,0,b.bottom)};i}
        col.addView(label("A M A N",34f,cyan));col.addView(label("J A R V I S   U L T R A  3.0",15f,cyan))
        col.addView(Core(),LinearLayout.LayoutParams(-1,dp(260)))
        status=label("STANDBY",19f,cyan);col.addView(status)
        col.addView(label("Hey Aman",26f));col.addView(label("কথা বলেই নিয়ন্ত্রণ করুন",16f))
        last=label("Ready",15f);col.addView(last)
        col.addView(label("LIVE NEWS  •  WEATHER  •  VOICE  •  LOCAL CONTROL",11f,cyan))
        setup=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        col.addView(setup)
        setup.addView(label("একবারের সেটআপ / One-time setup",17f,cyan))
        setup.addView(label("মাইক্রোফোন চালু রাখলে Android speech service আপনার কণ্ঠ প্রক্রিয়া করতে পারে; on-device উপলব্ধ না হলে নেটওয়ার্ক ব্যবহার হতে পারে। স্থায়ী নোটিফিকেশন দেখাবে।",13f))
        setup.addView(button("Enable hands-free assistant"){enable()})
        setup.addView(button("Allow screen navigation (optional)"){startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))})
        setup.addView(button("Allow WhatsApp notifications (optional)"){startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))})
        val auto=Switch(this).apply{text="WhatsApp Business FAQ auto-reply (opt-in)";setTextColor(Color.WHITE);isChecked=prefs.getBoolean("auto",false);setOnCheckedChangeListener{_,v->prefs.edit().putBoolean("auto",v).apply()}}
        setup.addView(auto)
        setup.addView(label("Only recognized business FAQs; no OTP, payment or group replies. No general AI model included.",12f))
        val lang=Spinner(this).apply{adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,listOf("বাংলা","हिन्दी","English"));setSelection(listOf("bn-IN","hi-IN","en-IN").indexOf(prefs.getString("lang","bn-IN")).coerceAtLeast(0));onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener{override fun onNothingSelected(p:android.widget.AdapterView<*>?){};override fun onItemSelected(p:android.widget.AdapterView<*>?,v:View?,n:Int,id:Long){prefs.edit().putString("lang",listOf("bn-IN","hi-IN","en-IN")[n]).apply()}}}
        setup.addView(lang)
        val city=EditText(this).apply{hint="Weather city";setTextColor(Color.WHITE);setHintTextColor(cyan);setText(prefs.getString("city","Malda"));setSingleLine(true)}
        setup.addView(city)
        setup.addView(button("Save city & hide setup"){prefs.edit().putString("city",city.text.toString().trim().ifEmpty{"Malda"}).apply();setup.visibility=View.GONE})
        col.addView(button("Setup / privacy / stop"){setup.visibility=if(setup.visibility==View.VISIBLE)View.GONE else View.VISIBLE})
        setup.addView(button("Stop listening"){prefs.edit().putBoolean("enabled",false).apply();stopService(Intent(this,UltraService::class.java))})
        setContentView(scroll)
        if(prefs.getBoolean("enabled",false)&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){startAssistant();setup.visibility=View.GONE}
    }
    private fun enable(){
        val needed=mutableListOf<String>()
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)needed.add(Manifest.permission.RECORD_AUDIO)
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)needed.add(Manifest.permission.CAMERA)
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)needed.add(Manifest.permission.POST_NOTIFICATIONS)
        if(needed.isNotEmpty())requestPermissions(needed.toTypedArray(),9)else startAssistant()
    }
    override fun onRequestPermissionsResult(r:Int,p:Array<out String>,g:IntArray){super.onRequestPermissionsResult(r,p,g);if(r==9&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)startAssistant()}
    private fun startAssistant(){try{startForegroundService(Intent(this,UltraService::class.java));prefs.edit().putBoolean("enabled",true).apply()}catch(e:Exception){status.text="Could not start microphone service"}}
    private val refresh=object:Runnable{override fun run(){status.text=UltraService.state;last.text=UltraService.last;handler.postDelayed(this,400)}}
    override fun onResume(){super.onResume();handler.post(refresh)}
    override fun onPause(){handler.removeCallbacks(refresh);super.onPause()}
    inner class Core:View(this@MainActivity){
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c:Canvas){
            val x=width/2f;val y=height*.48f;val r=min(width,height)*.37f;val t=(SystemClock.uptimeMillis()%8000)/8000f*360
            if(r<=0)return
            p.style=Paint.Style.FILL;p.shader=RadialGradient(x,y,r*1.25f,intArrayOf(Color.rgb(15,77,125),navy),null,Shader.TileMode.CLAMP);c.drawCircle(x,y,r*1.25f,p);p.shader=null
            p.style=Paint.Style.STROKE;p.strokeWidth=dp(1).toFloat();p.color=Color.rgb(24,85,125)
            for(i in 0..5)c.drawCircle(x,y,r*(.55f+i*.09f),p)
            p.color=cyan
            for(i in 0..95){val a=i*PI/48;val z=if(i%8==0)r*1.13f else r*1.06f;c.drawLine(x+(cos(a)*r).toFloat(),y+(sin(a)*r).toFloat(),x+(cos(a)*z).toFloat(),y+(sin(a)*z).toFloat(),p)}
            p.strokeWidth=dp(4).toFloat();for(i in 0..2)c.drawArc(x-r,y-r,x+r,y+r,t+i*120,65f,false,p)
            p.style=Paint.Style.FILL;p.textAlign=Paint.Align.CENTER;p.textSize=r*.8f;p.typeface=Typeface.DEFAULT_BOLD;c.drawText("A",x,y+r*.27f,p)
            if(isShown)postInvalidateDelayed(40)
        }
    }
}