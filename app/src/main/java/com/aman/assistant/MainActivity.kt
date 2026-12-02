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
    private lateinit var permissionStatus:TextView
    private var startAfterPermission=false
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
        col.addView(label("A M A N",34f,cyan));col.addView(label("J A R V I S   U L T R A  3.1",15f,cyan))
        col.addView(Core(),LinearLayout.LayoutParams(-1,dp(260)))
        status=label("STANDBY",19f,cyan);col.addView(status)
        col.addView(label("Hey Aman",26f));col.addView(label("কথা বলেই নিয়ন্ত্রণ করুন",16f))
        last=label("Ready",15f);col.addView(last)
        col.addView(label("LIVE NEWS  •  WEATHER  •  VOICE  •  LOCAL CONTROL",11f,cyan))
        setup=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        col.addView(setup)
        setup.addView(label("একবারের সেটআপ / Permission Center",17f,cyan))
        permissionStatus=label("",15f,cyan);setup.addView(permissionStatus)
        setup.addView(label("প্রথমে মাইক্রোফোন অনুমতি দিন। Accessibility ও Notification access ঐচ্ছিক। Android যদি Restricted setting দেখায়, App info-তে Android-এর নিজস্ব অনুমোদনের নির্দেশ অনুসরণ করুন। শুধুমাত্র বিশ্বাসযোগ্য অ্যাপের জন্য এই অনুমতি দিন।",13f))
        setup.addView(button("App info / Android permissions"){appInfo()})
        setup.addView(label("মাইক্রোফোন চালু রাখলে Android speech service আপনার কণ্ঠ প্রক্রিয়া করতে পারে; on-device উপলব্ধ না হলে নেটওয়ার্ক ব্যবহার হতে পারে। স্থায়ী নোটিফিকেশন দেখাবে।",13f))
        setup.addView(button("1. Microphone / Start assistant"){enable()})
        setup.addView(button("2. Notification permission"){if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),10)else updatePermissions()})
        setup.addView(button("Camera permission (torch only)"){if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)requestPermissions(arrayOf(Manifest.permission.CAMERA),12)else updatePermissions()})
        setup.addView(button("3. Screen navigation (optional)"){safeSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)})
        setup.addView(button("4. WhatsApp notification access (optional)"){safeSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)})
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
        updatePermissions()
        if(UltraService.instance!=null){setup.visibility=View.GONE}
    }
    private fun granted(p:String)=checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED
    private fun appInfo(){try{startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+packageName)))}catch(e:Exception){safeSettings(Settings.ACTION_SETTINGS)}}
    private fun safeSettings(action:String){try{startActivity(Intent(action))}catch(e:Exception){Toast.makeText(this,"Android Settings unavailable",Toast.LENGTH_LONG).show()}}
    private fun updatePermissions(){
        val access=Settings.Secure.getString(contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().split(":").any{ComponentName.unflattenFromString(it)==ComponentName(this,UltraAccess::class.java)}
        val notifications=(getSystemService(NOTIFICATION_SERVICE) as NotificationManager).isNotificationListenerAccessGranted(ComponentName(this,UltraMessages::class.java))
        fun state(v:Boolean)=if(v)"Allowed" else "Not allowed"
        val mic=granted(Manifest.permission.RECORD_AUDIO)
        val post=Build.VERSION.SDK_INT<33||granted(Manifest.permission.POST_NOTIFICATIONS)
        permissionStatus.text="Microphone: "+state(mic)+"\nNotifications: "+state(post)+"\nScreen control: "+state(access)+"\nWhatsApp access: "+state(notifications)+"\nCamera: "+state(granted(Manifest.permission.CAMERA))
        if(!mic)permissionStatus.append("\nMicrophone permission is required for voice.")
    }
    private fun enable(){
        if(!granted(Manifest.permission.RECORD_AUDIO)){
            if(prefs.getBoolean("micAsked",false)&&!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)){
                AlertDialog.Builder(this).setTitle("Microphone permission").setMessage("Android may have disabled the permission prompt. Open App info > Permissions > Microphone > Allow while using the app, then return and start AMAN.").setPositiveButton("Open App info"){_,_->appInfo()}.setNegativeButton("Cancel",null).show()
            }else{prefs.edit().putBoolean("micAsked",true).apply();requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),9)}
        }else startAssistant()
    }
    override fun onRequestPermissionsResult(r:Int,p:Array<out String>,g:IntArray){
        super.onRequestPermissionsResult(r,p,g);updatePermissions()
        if(r==9&&granted(Manifest.permission.RECORD_AUDIO)){startAfterPermission=true;handler.postDelayed({if(startAfterPermission&&hasWindowFocus()){startAfterPermission=false;startAssistant()}},300)}
        else if(r==9)Toast.makeText(this,"Microphone not granted. Voice is disabled.",Toast.LENGTH_LONG).show()
    }
    override fun onWindowFocusChanged(hasFocus:Boolean){super.onWindowFocusChanged(hasFocus);if(hasFocus&&startAfterPermission){startAfterPermission=false;startAssistant()}}
    private fun startAssistant(){if(!granted(Manifest.permission.RECORD_AUDIO)){updatePermissions();return};try{startForegroundService(Intent(this,UltraService::class.java));prefs.edit().putBoolean("enabled",true).apply();Toast.makeText(this,"AMAN starting",Toast.LENGTH_SHORT).show()}catch(e:Exception){Toast.makeText(this,"Could not start microphone service. Open AMAN and try again.",Toast.LENGTH_LONG).show()}}
    private val refresh=object:Runnable{override fun run(){status.text=UltraService.state;last.text=UltraService.last;handler.postDelayed(this,400)}}
    override fun onResume(){super.onResume();updatePermissions();handler.post(refresh)}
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