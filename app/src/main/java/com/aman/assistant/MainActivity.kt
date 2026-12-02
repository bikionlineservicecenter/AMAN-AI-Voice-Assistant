package com.aman.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.provider.AlarmClock
import android.speech.*
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.*
import android.widget.*
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.*

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private val cyan=Color.rgb(45,218,255)
    private val muted=Color.rgb(151,184,207)
    private val navy=Color.rgb(4,13,28)
    private val panel=Color.rgb(11,30,50)
    private val handler=Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("aman_pro",MODE_PRIVATE) }
    private var language="bn-IN"
    private var recognizer: SpeechRecognizer?=null
    private var tts:TextToSpeech?=null
    private var ttsReady=false
    private var listening=false
    private var wake=false
    private var followup=false
    private var active=false
    private var speaking=false
    private var pending=false
    private var token=""
    private var torchOn=false
    private lateinit var status:TextView
    private lateinit var activity:TextView
    private lateinit var mic:TextView
    private lateinit var wakeButton:TextView
    private lateinit var input:EditText
    private lateinit var orb:Orb
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun bg(fill:Int=panel,stroke:Int=Color.rgb(26,71,104),radius:Int=18)=GradientDrawable().apply {
        setColor(fill); setStroke(dp(1),stroke); cornerRadius=dp(radius).toFloat()
    }
    private fun text(s:String,size:Float=14f,color:Int=Color.WHITE,bold:Boolean=false)=TextView(this).apply {
        text=s; textSize=size; setTextColor(color); if(bold) setTypeface(null,Typeface.BOLD)
        gravity=Gravity.CENTER_VERTICAL
    }
    private fun button(s:String,action:()->Unit)=text(s,14f,cyan,true).apply {
        gravity=Gravity.CENTER; minHeight=dp(48); background=bg(); setPadding(dp(8),dp(8),dp(8),dp(8)); setOnClickListener{action()}
    }
    private fun LinearLayout.add(v:View,h:Int=-2,margin:Int=10){
        addView(v,LinearLayout.LayoutParams(-1,if(h<0)h else dp(h)).apply { bottomMargin=dp(margin) })
    }
    private fun row(vararg items:View)=LinearLayout(this).apply {
        orientation=LinearLayout.HORIZONTAL
        items.forEachIndexed { i,v -> addView(v,LinearLayout.LayoutParams(0,-2,1f).apply { if(i>0)leftMargin=dp(8) }) }
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        language=prefs.getString("lang","bn-IN") ?: "bn-IN"
        window.statusBarColor=navy; window.navigationBarColor=navy
        val sc=ScrollView(this).apply { isFillViewport=true; setBackgroundColor(navy) }
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(17),dp(12),dp(17),dp(20)) }
        sc.addView(root)
        sc.setOnApplyWindowInsetsListener { v,ins ->
            if(Build.VERSION.SDK_INT>=30){val bars=ins.getInsets(WindowInsets.Type.systemBars()); v.setPadding(0,bars.top,0,bars.bottom)}
            ins
        }
        val head=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        head.addView(text("AMAN AI  /  JARVIS PRO",19f,Color.WHITE,true),LinearLayout.LayoutParams(0,dp(48),1f))
        head.addView(button("⚙"){settings()},LinearLayout.LayoutParams(dp(52),dp(48)))
        root.add(head)
        root.add(text("PERSONAL ASSISTANT   •   NATIVE ANDROID",10f,muted,true))
        status=text("LOCAL COMMANDS READY",12f,cyan,true).apply{gravity=Gravity.CENTER;background=bg();setPadding(0,dp(9),0,dp(9))}
        root.add(status)
        orb=Orb();root.add(orb,220,0)
        wakeButton=button("Hey Aman  •  OFF"){toggleWake()}
        root.add(wakeButton,44)
        root.add(text("আমি আমান। কী করতে পারি?",18f,Color.WHITE,true).apply{gravity=Gravity.CENTER})
        mic=button("🎙  TAP TO SPEAK"){if(listening){wake=false;updateWake();stopListening();status.text="Ready"}else{followup=true;startListening()}}
        root.add(mic,58)
        root.add(text("QUICK ACTIONS",11f,muted,true))
        root.add(row(button("◉ Voice"){followup=true;startListening()},button("▤ AI Chat"){input.requestFocus();(getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(input,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)},button("▣ Apps"){apps()}))
        root.add(row(button("☎ Phone"){launch(Intent(Intent.ACTION_DIAL),"Phone")},button("WhatsApp"){openApp("com.whatsapp","WhatsApp","com.whatsapp.w4b")},button("▱ Files"){files()}))
        root.add(row(button("◈ Torch"){torch(!torchOn)},button("◷ Alarm"){launch(Intent(AlarmClock.ACTION_SET_ALARM),"Alarm")},button("▣ Camera"){launch(Intent("android.media.action.IMAGE_CAPTURE"),"Camera")}))
        root.add(text("COMMAND CENTER",11f,muted,true))
        input=EditText(this).apply { hint="বাংলা, हिन्दी, English...";setTextColor(Color.WHITE);setHintTextColor(muted);textSize=15f;minHeight=dp(52);setPadding(dp(12),dp(8),dp(12),dp(8));background=bg();inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
        root.add(input)
        root.add(button("SEND COMMAND  ›"){val s=input.text.toString().trim();if(s.isNotEmpty()){input.setText("");command(s)}})
        activity=text("No commands yet",14f,Color.WHITE).apply {background=bg();setPadding(dp(14),dp(14),dp(14),dp(14));minHeight=dp(76)}
        root.add(text("LAST ACTIVITY",11f,muted,true));root.add(activity)
        root.add(button("Permissions & AI settings"){settings()})
        root.add(text("v2.0 • Wake mode works while this screen is open. Online AI requires your own API key.",11f,muted))
        setContentView(sc)
        tts=TextToSpeech(this,this)
    }
    override fun onInit(code:Int){ttsReady=code==TextToSpeech.SUCCESS;if(ttsReady){tts?.language=Locale.forLanguageTag(language);tts?.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
        override fun onStart(id:String?){}
        override fun onDone(id:String?){runOnUiThread{speaking=false;resumeWake()}}
        @Deprecated("Deprecated in Java") override fun onError(id:String?){runOnUiThread{speaking=false;resumeWake()}}
    })}}
    private fun updateWake(){wakeButton.text=if(wake)"Hey Aman  •  ON (APP OPEN)" else "Hey Aman  •  OFF"}
    private fun toggleWake(){wake=!wake;followup=false;updateWake();if(wake)startListening()else{stopListening();status.text="Ready"}}
    private fun stopListening(){listening=false;recognizer?.destroy();recognizer=null;orb.level=0f;mic.text="🎙  TAP TO SPEAK"}
    private fun resumeWake(){if(wake&&active&&!speaking&&!listening&&!pending)handler.postDelayed({if(wake&&active&&!speaking&&!listening&&!pending)startListening()},700)}
    private fun startListening(){
        if(!active||listening||speaking||pending)return
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),11);return}
        if(!SpeechRecognizer.isRecognitionAvailable(this)){status.text="Speech service unavailable — use typing";wake=false;updateWake();return}
        try{
            recognizer?.destroy()
            recognizer=SpeechRecognizer.createSpeechRecognizer(this)
            recognizer?.setRecognitionListener(object:RecognitionListener{
                override fun onReadyForSpeech(p:Bundle?){status.text=if(wake&&!followup)"LISTENING FOR HEY AMAN" else "LISTENING…";mic.text="■  STOP LISTENING"}
                override fun onBeginningOfSpeech(){}
                override fun onRmsChanged(r:Float){orb.level=((r+2)/12).coerceIn(0f,1f)}
                override fun onBufferReceived(b:ByteArray?){}
                override fun onEndOfSpeech(){orb.level=0f;status.text="Processing…"}
                override fun onError(e:Int){stopListening();status.text=when(e){SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE->"Voice language unavailable — check Google Speech settings";SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS->"Microphone permission required";else->"Voice not recognized ($e). Tap to retry."};if(e==12||e==13||e==9){wake=false;updateWake()}else resumeWake()}
                override fun onResults(b:Bundle?){
                    val s=b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty();stopListening()
                    if(s.isBlank()){resumeWake();return}
                    if(wake&&!followup){
                        val re=Regex("hey\\s+am[ao]n|হে আমান|হেই আমান|হে আমন|हे अमन",RegexOption.IGNORE_CASE)
                        if(!re.containsMatchIn(s)){resumeWake();return}
                        val cmd=re.replace(s,"").trim()
                        if(cmd.isEmpty()){followup=true;reply(local("হ্যাঁ, বলুন","जी, बोलिए","Yes, tell me"))}else command(cmd)
                    }else{followup=false;command(s)}
                }
                override fun onPartialResults(b:Bundle?){}
                override fun onEvent(e:Int,b:Bundle?){}
            })
            val i=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);putExtra(RecognizerIntent.EXTRA_LANGUAGE,language);putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,false)}
            listening=true;recognizer?.startListening(i)
        }catch(e:Exception){stopListening();status.text="Speech service could not start"}
    }
    override fun onRequestPermissionsResult(r:Int,p:Array<out String>,g:IntArray){super.onRequestPermissionsResult(r,p,g);if(r==11&&g.firstOrNull()==PackageManager.PERMISSION_GRANTED)startListening() else if(r==12&&g.firstOrNull()==PackageManager.PERMISSION_GRANTED)torch(true) else {status.text="Permission not granted";wake=false;updateWake()}}
    private fun local(b:String,h:String,e:String)=when(language){"bn-IN"->b;"hi-IN"->h;else->e}
    private fun reply(s:String){
        activity.text=s;status.text="AMAN  •  RESPONSE"
        if(ttsReady&&active){tts?.language=Locale.forLanguageTag(language);speaking=true;val r=tts?.speak(s.take(500),TextToSpeech.QUEUE_FLUSH,null,"reply");if(r!=TextToSpeech.SUCCESS){speaking=false;resumeWake()}}else resumeWake()
    }
    private fun launch(i:Intent,label:String){try{startActivity(i);activity.text="Opened: "+label;status.text="ACTION OPENED"}catch(e:Exception){reply("Not available: "+label)}}
    private fun openApp(pkg:String,label:String,alt:String=""){val i=packageManager.getLaunchIntentForPackage(pkg)?:if(alt.isNotEmpty())packageManager.getLaunchIntentForPackage(alt)else null;if(i==null)reply("$label is not installed or available")else launch(i,label)}
    private fun apps(){
        val q=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list=packageManager.queryIntentActivities(q,0).filter{it.activityInfo.packageName!=packageName}.distinctBy{it.activityInfo.packageName}.sortedBy{it.loadLabel(packageManager).toString().lowercase()}
        if(list.isEmpty()){reply("No available apps");return}
        AlertDialog.Builder(this).setTitle("Open an app").setItems(list.map{it.loadLabel(packageManager).toString()}.toTypedArray()){_,n->openApp(list[n].activityInfo.packageName,list[n].loadLabel(packageManager).toString())}.show()
    }
    private fun files(){try{startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),21)}catch(e:Exception){reply("File picker unavailable")}}
    override fun onActivityResult(r:Int,c:Int,d:Intent?){super.onActivityResult(r,c,d);if(r==21&&c==RESULT_OK){val u=d?.data?:return;launch(Intent(Intent.ACTION_VIEW).setDataAndType(u,contentResolver.getType(u)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Selected file")}}
    private fun torch(on:Boolean){
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.CAMERA),12);return}
        try{val cm=getSystemService(CAMERA_SERVICE) as CameraManager;val id=cm.cameraIdList.firstOrNull{cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE)==true};if(id==null){reply("Flash unavailable");return};cm.setTorchMode(id,on);torchOn=on;reply(if(on)"Torch on" else "Torch off")}catch(e:Exception){reply("Torch unavailable")}
    }
    private fun command(s:String){
        stopListening();activity.text="You: $s"
        val c=s.lowercase(Locale.ROOT)
        fun has(vararg a:String)=a.any{c.contains(it)}
        when {
            has("torch","flashlight","টর্চ","টর্চলাইট","टॉर्च")->torch(!has("off","বন্ধ","बंद"))
            has("whatsapp","হোয়াটসঅ্যাপ","হোয়াটসঅ্যাপ","ওয়াটসঅ্যাপ","व्हाट्सएप")->openApp("com.whatsapp","WhatsApp","com.whatsapp.w4b")
            has("youtube","ইউটিউব","यूट्यूब")->openApp("com.google.android.youtube","YouTube")
            has("camera","ক্যামেরা","कैमरा")->launch(Intent("android.media.action.IMAGE_CAPTURE"),"Camera")
            has("settings","সেটিংস","सेटिंग")->launch(Intent(Settings.ACTION_SETTINGS),"Settings")
            has("alarm","অ্যালার্ম","अलार्म")->launch(Intent(AlarmClock.ACTION_SET_ALARM),"Alarm")
            has("call","phone","ফোন","কল কর","कॉल")-> {val num=Regex("[+0-9][0-9 -]{5,17}").find(c)?.value?.replace(" ","")?.replace("-","");launch(Intent(Intent.ACTION_DIAL,Uri.parse("tel:"+ (num?:""))),"Dialer — confirm call")}
            has("open files","ফাইল খোলো","फाइल खोलो")->files()
            has("open billing","বিলিং খোলো")->launch(Intent(Intent.ACTION_VIEW,Uri.parse("https://bikionlineservicecenter.github.io/")),"Billing website")
            has("open browser","ব্রাউজার খোলো","ब्राउज़र")->launch(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com")),"Browser")
            has("time","সময়","সময়","সময়টা","समय")->reply(local("এখন সময় ","अभी समय ","The time is ")+java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT,Locale.forLanguageTag(language)).format(java.util.Date()))
            has("date","তারিখ","तारीख")->reply(java.text.DateFormat.getDateInstance(java.text.DateFormat.FULL,Locale.forLanguageTag(language)).format(java.util.Date()))
            else->online(s)
        }
    }
    private fun settings(){
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(10),dp(20),dp(10))}
        val lang=Spinner(this);lang.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("বাংলা","हिन्दी","English"));lang.setSelection(listOf("bn-IN","hi-IN","en-IN").indexOf(language).coerceAtLeast(0));box.addView(lang)
        val key=EditText(this).apply{hint="OpenAI API key (session only)";inputType=129;setText(token);setSingleLine(true)}
        box.addView(key)
        box.addView(button("Android permission settings"){launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+packageName)),"App permissions")})
        box.addView(button("Speech service settings"){launch(Intent(Settings.ACTION_SETTINGS),"Android settings")})
        box.addView(text("AI chat is optional and uses your API account. Key is not saved. Wake mode is foreground only.",12f,muted))
        AlertDialog.Builder(this).setTitle("AMAN Settings").setView(box).setPositiveButton("Save"){_,_->language=listOf("bn-IN","hi-IN","en-IN")[lang.selectedItemPosition];prefs.edit().putString("lang",language).apply();token=key.text.toString().trim();tts?.language=Locale.forLanguageTag(language);status.text="Settings saved"}.setNegativeButton("Cancel",null).show()
    }
    private fun online(s:String){
        if(token.isBlank()){reply(local("এই কমান্ডটি এখন সমর্থিত নয়। AI Chat ব্যবহার করতে Settings-এ API key দিন।","AI Chat के लिए Settings में API key डालें।","Command not supported offline. Set an API key in Settings for AI chat."));return}
        if(pending){status.text="An AI request is already running";return}
        pending=true;status.text="ASKING AI…";val k=token;val lang=language
        thread{
            val ans=try{
                val conn=URL("https://api.openai.com/v1/chat/completions").openConnection() as HttpURLConnection
                try{conn.requestMethod="POST";conn.connectTimeout=15000;conn.readTimeout=30000;conn.doOutput=true;conn.setRequestProperty("Authorization","Bearer "+k);conn.setRequestProperty("Content-Type","application/json")
                    val body=JSONObject().put("model","gpt-4o-mini").put("messages",JSONArray().put(JSONObject().put("role","system").put("content","You are Aman. Reply concisely in "+lang+". You cannot execute device actions.")).put(JSONObject().put("role","user").put("content",s)))
                    conn.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}
                    if(conn.responseCode in 200..299)JSONObject(conn.inputStream.bufferedReader().use{it.readText()}).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content") else "AI connection returned HTTP "+conn.responseCode
                }finally{conn.disconnect()}
            }catch(e:Exception){"AI connection failed. Check network and key."}
            runOnUiThread{pending=false;if(!isFinishing&&!isDestroyed)reply(ans)}
        }
    }
    override fun onResume(){super.onResume();active=true;resumeWake()}
    override fun onPause(){active=false;stopListening();super.onPause()}
    override fun onDestroy(){handler.removeCallbacksAndMessages(null);stopListening();tts?.stop();tts?.shutdown();super.onDestroy()}
    inner class Orb:View(this@MainActivity){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        var level=0f;set(v){field=v;invalidate()}
        override fun onDraw(c:Canvas){
            super.onDraw(c)
            val x=width/2f;val y=height*.43f;val r=min(width*.33f,height*.38f);val t=(SystemClock.uptimeMillis()%10000)/10000f*360
            p.style=Paint.Style.FILL;p.shader=RadialGradient(x,y,r*1.2f,intArrayOf(Color.rgb(13,70,109),navy),null,Shader.TileMode.CLAMP);c.drawCircle(x,y,r*1.2f,p);p.shader=null
            p.style=Paint.Style.STROKE;p.strokeWidth=dp(1).toFloat();p.color=Color.rgb(24,83,120);for(i in 0..3)c.drawCircle(x,y,r*(.67f+i*.10f),p)
            for(i in 0..71){val a=i*PI/36;val rr=r*.98;val z=if(i%6==0)r*1.09 else r*1.035;p.color=if(i%6==0)cyan else Color.rgb(23,70,100);c.drawLine(x+(cos(a)*rr).toFloat(),y+(sin(a)*rr).toFloat(),x+(cos(a)*z).toFloat(),y+(sin(a)*z).toFloat(),p)}
            p.color=cyan;p.strokeWidth=dp(4).toFloat();for(i in 0..2)c.drawArc(x-r,y-r,x+r,y+r,t+i*120,53f+level*22,false,p)
            p.color=Color.rgb(39,119,219);p.strokeWidth=dp(2).toFloat();c.drawArc(x-r*.82f,y-r*.82f,x+r*.82f,y+r*.82f,-t,130f,false,p)
            p.style=Paint.Style.FILL;p.color=cyan;p.typeface=Typeface.create("sans-serif-light",Typeface.BOLD);p.textAlign=Paint.Align.CENTER;p.textSize=r*.78f;c.drawText("A",x,y+r*.28f,p)
            val yy=height*.91f;p.strokeWidth=dp(2).toFloat();p.strokeCap=Paint.Cap.ROUND
            for(i in -25..25){val a=abs(sin(i*.72+t*.05))*exp(-abs(i)/12.0);val h=((2+a*(10+level*26))*resources.displayMetrics.density).toFloat();p.color=if(i%3==0)Color.WHITE else cyan;val xx=x+i*width/60f;c.drawLine(xx,yy-h,xx,yy+h,p)}
            if(isShown)postInvalidateDelayed(40)
        }
    }
}
