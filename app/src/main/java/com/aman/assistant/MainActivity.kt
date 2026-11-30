package com.aman.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.*
import android.provider.AlarmClock
import android.provider.Settings
import android.speech.*
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.*
import android.widget.*
import org.json.*
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private val cyan=Color.rgb(105,225,255)
    private val bg=Color.rgb(4,12,24)
    private val panel=Color.rgb(12,32,49)
    private val handler=Handler(Looper.getMainLooper())
    private val prefs by lazy {getSharedPreferences("aman_pro",MODE_PRIVATE)}
    private val languages=listOf(Pair("বাংলা","bn-IN"),Pair("हिन्दी","hi-IN"),Pair("English","en-IN"),Pair("অসমীয়া","as-IN"),Pair("बड़ो","brx-IN"),Pair("डोगरी","doi-IN"),Pair("ગુજરાતી","gu-IN"),Pair("ಕನ್ನಡ","kn-IN"),Pair("Kashmiri","ks-IN"),Pair("कोंकणी","kok-IN"),Pair("मैथिली","mai-IN"),Pair("മലയാളം","ml-IN"),Pair("Manipuri","mni-IN"),Pair("मराठी","mr-IN"),Pair("नेपाली","ne-IN"),Pair("ଓଡ଼ିଆ","or-IN"),Pair("ਪੰਜਾਬੀ","pa-IN"),Pair("संस्कृतम्","sa-IN"),Pair("ᱥᱟᱱᱛᱟᱲᱤ","sat-IN"),Pair("Sindhi","sd-IN"),Pair("தமிழ்","ta-IN"),Pair("తెలుగు","te-IN"),Pair("اردو","ur-IN"),Pair("भोजपुरी","bho-IN"),Pair("राजस्थानी","raj-IN"),Pair("Mizo","lus-IN"),Pair("Kokborok","trp-IN"),Pair("Khasi","kha-IN"))
    private var lang="bn-IN"
    private var offline=false
    private var wake=false
    private var awaiting=false
    private var active=false
    private var listening=false
    private var speaking=false
    private var busy=false
    private var ready=false
    private var generation=0
    private var utterance=0
    private var recognizer:SpeechRecognizer?=null
    private var tts:TextToSpeech?=null
    private lateinit var status:TextView
    private lateinit var transcript:TextView
    private lateinit var content:LinearLayout
    private lateinit var input:EditText
    private var token=""
    private var endpoint=""
    private var model="gpt-4o-mini"
    private val history=JSONArray()
    private var tab="Voice"
    private var notes=""
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun locale()=Locale.forLanguageTag(lang)
    private fun reply(bn:String,hi:String,en:String)=when(lang){"bn-IN"->bn;"hi-IN"->hi;else->en}
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.statusBarColor=bg
        window.navigationBarColor=bg
        lang=prefs.getString("language","bn-IN")?:"bn-IN"
        offline=prefs.getBoolean("offline",false)
        endpoint=prefs.getString("endpoint","")?:""
        model=prefs.getString("model","gpt-4o-mini")?:"gpt-4o-mini"
        notes=prefs.getString("notes","")?:""
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(bg);setPadding(dp(16),dp(12),dp(16),dp(8))}
        root.setOnApplyWindowInsetsListener{v,i->v.setPadding(dp(16),i.systemWindowInsetTop+dp(8),dp(16),i.systemWindowInsetBottom+dp(8));i}
        root.addView(label("A M A N  •  PRO",27,true))
        root.addView(label("ULTRA INFINITY  /  MOBILE PREVIEW",11))
        status=label("SYSTEM READY",14,true);root.addView(status)
        val scroll=ScrollView(this).apply{isFillViewport=true}
        content=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(0,dp(8),0,dp(8))}
        scroll.addView(content)
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val nav=LinearLayout(this)
        for(name in listOf("Voice","Chat","Control","Settings")){
            nav.addView(button(name){show(name)},LinearLayout.LayoutParams(0,dp(48),1f).apply{setMargins(dp(2),0,dp(2),0)})
        }
        root.addView(nav)
        setContentView(root)
        root.requestApplyInsets()
        tts=TextToSpeech(this,this)
        show("Voice")
    }
    private fun label(s:String,size:Int=14,bold:Boolean=false)=TextView(this).apply{text=s;textSize=size.toFloat();setTextColor(cyan);gravity=Gravity.CENTER;setPadding(dp(4),dp(6),dp(4),dp(6));if(bold)setTypeface(null,Typeface.BOLD)}
    private fun shape(color:Int)=GradientDrawable().apply{setColor(color);cornerRadius=dp(12).toFloat();setStroke(dp(1),Color.rgb(38,90,119))}
    private fun button(s:String,click:()->Unit)=Button(this).apply{text=s;isAllCaps=false;setTextColor(cyan);textSize=13f;background=shape(panel);setOnClickListener{click()}}
    private fun add(v:View){content.addView(v,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(8)})}
    private fun edit(hintText:String,value:String="",secret:Boolean=false)=EditText(this).apply{hint=hintText;setText(value);setTextColor(Color.WHITE);setHintTextColor(Color.LTGRAY);setPadding(dp(12),dp(10),dp(12),dp(10));background=shape(panel);if(secret)inputType=129}
    private var lastText="বলুন: Hey Aman"
    private fun show(name:String){
        tab=name;content.removeAllViews()
        when(name){
            "Voice"->{
                content.addView(Hologram(),LinearLayout.LayoutParams(-1,dp(248)))
                add(label("AT YOUR SERVICE, SIR",18,true))
                transcript=label(lastText,16);add(transcript)
                add(button("🎙 Speak now"){wake=false;awaiting=false;if(listening)stopListening() else listen()})
                add(button(if(wake)"Disable Hey Aman" else "Enable Hey Aman (app open)"){
                    wake=!wake;awaiting=false;show("Voice");if(wake)listen() else stopListening()
                })
                add(label("Foreground voice • device speech engine",11))
            }
            "Chat"->{
                transcript=label(lastText,16);add(transcript)
                input=edit("Type a question or command");add(input)
                add(button("Send"){val s=input.text.toString().trim();if(s.isNotEmpty()){input.setText("");command(s)}})
                add(button("Clear conversation"){history.length().let{n->repeat(n){history.remove(0)}};lastText="Conversation cleared";show("Chat")})
                add(label("Online answers require your configured AI provider. Local commands work without a provider.",12))
            }
            "Control"->{
                add(label("DEVICE COMMAND CENTER",18,true))
                val controls=listOf("Battery" to "battery","Time" to "time","Torch ON" to "torch on","Torch OFF" to "torch off","Volume +" to "volume up","Volume −" to "volume down","Camera" to "camera","WhatsApp" to "open whatsapp","Chrome" to "open chrome","Wi-Fi settings" to "wifi settings","Alarm" to "alarm","Bluetooth settings" to "bluetooth settings","Settings" to "settings")
                for(pair in controls.chunked(2)){
                    val row=LinearLayout(this);for((title,cmd) in pair)row.addView(button(title){command(cmd)},LinearLayout.LayoutParams(0,dp(52),1f).apply{setMargins(dp(3),0,dp(3),0)})
                    add(row)
                }
                add(button("My notes"){notesDialog()})
                add(label("PC Connect • not installed in this mobile preview",12))
            }
            "Settings"->{
                add(label("BHARAT LANGUAGE ENGINE",18,true))
                val spinner=Spinner(this).apply{adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,languages.map{it.first});setSelection(languages.indexOfFirst{it.second==lang}.coerceAtLeast(0));onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener{
                    override fun onNothingSelected(p:android.widget.AdapterView<*>?){}
                    override fun onItemSelected(p:android.widget.AdapterView<*>?,v:View?,position:Int,id:Long){lang=languages[position].second;prefs.edit().putString("language",lang).apply();if(ready)tts?.setLanguage(locale())}
                }}
                add(spinner);add(label("28 language choices; speech/voice availability depends on installed engines.",12))
                add(Switch(this).apply{text="Prefer offline speech recognition";setTextColor(cyan);isChecked=offline;setOnCheckedChangeListener{_,v->offline=v;prefs.edit().putBoolean("offline",v).apply()}})
                add(label("ONLINE AI CONNECTION",17,true))
                val urlField=edit("HTTPS chat completions endpoint",endpoint);add(urlField)
                val modelField=edit("Model identifier",model);add(modelField)
                val keyField=edit("API token (session only)",token,true);add(keyField)
                add(button("Save connection"){val u=urlField.text.toString().trim();if(u.isNotEmpty()&&!u.startsWith("https://")){status.text="HTTPS required"}else{endpoint=u;model=modelField.text.toString().trim().ifBlank{"gpt-4o-mini"};token=keyField.text.toString();prefs.edit().putString("endpoint",endpoint).putString("model",model).apply();status.text="Connection saved; not yet tested"}})
                add(button("Test voice"){say(reply("আমি আমান, বলুন কী করতে হবে।","मैं अमन हूँ। बताइए।","I am Aman. How may I assist you?"))})
                add(button("Stop microphone"){wake=false;awaiting=false;stopListening()})
                add(button("Clear saved notes"){AlertDialog.Builder(this).setMessage("Delete all local notes?").setPositiveButton("Delete"){_,_->notes="";prefs.edit().remove("notes").apply()}.setNegativeButton("Cancel",null).show()})
                add(label("Preview build • no bundled AI subscription • no background microphone • no PC agent",12))
            }
        }
    }
    override fun onInit(code:Int){
        if(code==TextToSpeech.SUCCESS){ready=true;tts?.setLanguage(locale());tts?.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
            override fun onStart(id:String?){}
            override fun onDone(id:String?){runOnUiThread{finishSpeaking(id)}}
            override fun onError(id:String?){runOnUiThread{finishSpeaking(id)}}
        })}
    }
    private fun finishSpeaking(id:String?){if(id!="aman_"+utterance)return;speaking=false;if(active&&wake)handler.postDelayed({if(wake)listen()},400)}
    private fun say(s:String){
        lastText=s;if(::transcript.isInitialized&&tab in listOf("Voice","Chat"))transcript.text=s
        status.text=s.take(110);stopListening(false);speaking=true
        val id="aman_"+(++utterance);val voice=tts
        if(!ready||voice==null||voice.setLanguage(locale())<0){status.text="Text answer ready • voice unavailable for selected language";finishSpeaking(id);return}
        if(voice.speak(s.take(1500),TextToSpeech.QUEUE_FLUSH,null,id)==TextToSpeech.ERROR)finishSpeaking(id)
    }
    private fun stopListening(update:Boolean=true){generation++;listening=false;recognizer?.destroy();recognizer=null;if(update)status.text="SYSTEM READY"}
    private fun listen(){
        if(!active||speaking||listening||busy)return
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),11);return}
        if(!SpeechRecognizer.isRecognitionAvailable(this)){status.text="Speech service unavailable";return}
        stopListening(false);val ticket=++generation
        try{
            val r=SpeechRecognizer.createSpeechRecognizer(this);recognizer=r
            r.setRecognitionListener(object:RecognitionListener{
                override fun onReadyForSpeech(p:Bundle?){if(ticket==generation)status.text=if(wake&&!awaiting)"LISTENING FOR HEY AMAN" else "LISTENING…"}
                override fun onBeginningOfSpeech(){}
                override fun onRmsChanged(rmsdB:Float){}
                override fun onBufferReceived(buffer:ByteArray?){}
                override fun onEndOfSpeech(){if(ticket==generation)status.text="PROCESSING…"}
                override fun onPartialResults(p:Bundle?){}
                override fun onEvent(eventType:Int,params:Bundle?){}
                override fun onError(error:Int){
                    if(ticket!=generation)return
                    stopListening(false);status.text="Voice error $error • check speech language/service"
                    if(wake&&active&&error !in listOf(9,12,13))handler.postDelayed({if(wake)listen()},1600)
                }
                override fun onResults(results:Bundle?){
                    if(ticket!=generation)return
                    val heard=results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    stopListening(false)
                    if(heard.isBlank()){status.text="No speech recognized";return}
                    if(wake&&!awaiting){
                        val regex=Regex("hey\\s+(aman|amon|amān)|হেই?\\s*আমান|হে\\s*আমান|हे\\s*अमन",RegexOption.IGNORE_CASE)
                        if(!regex.containsMatchIn(heard)){handler.postDelayed({if(wake)listen()},500);return}
                        val cmd=regex.replace(heard,"").trim()
                        if(cmd.isBlank()){awaiting=true;say(reply("হ্যাঁ বলুন, স্যার।","जी बोलिए, सर।","Yes, Sir?"));return}
                        command(cmd)
                    }else{awaiting=false;command(heard)}
                }
            })
            listening=true
            r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply{
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE,lang)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,offline)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,false)
            })
        }catch(e:Exception){stopListening(false);status.text="Speech service error"}
    }
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<String>,grantResults:IntArray){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==11&&grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED)listen()
        else if(requestCode==12)status.text="Retry torch command after permission"
    }
    private fun launch(i:Intent):String=try{startActivity(i);"Opened"}catch(e:Exception){"App or action unavailable"}
    private fun app(packages:List<String>,name:String):String{
        for(p in packages){val i=packageManager.getLaunchIntentForPackage(p);if(i!=null)return launch(i)+" "+name}
        return "$name not installed"
    }
    private fun notesDialog(){
        val field=edit("Your private notes",notes)
        AlertDialog.Builder(this).setTitle("Local notes").setView(field).setPositiveButton("Save"){_,_->notes=field.text.toString();prefs.edit().putString("notes",notes).apply()}.setNegativeButton("Cancel",null).show()
    }
    private fun command(raw:String){
        val c=raw.lowercase(Locale.ROOT).trim()
        status.text="PROCESSING…"
        val answer:String?=when{
            c in listOf("time","what time is it","সময়","সময়","কটা বাজে","समय")->reply("এখন "+java.text.DateFormat.getTimeInstance().format(java.util.Date()),"अभी "+java.text.DateFormat.getTimeInstance().format(java.util.Date()),"Time: "+java.text.DateFormat.getTimeInstance().format(java.util.Date()))
            c in listOf("date","তারিখ","तारीख")->java.text.DateFormat.getDateInstance().format(java.util.Date())
            c in listOf("battery","battery status","ব্যাটারি","बैटरी")->"Battery "+(getSystemService(BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)+"%"
            c in listOf("torch on","torch off","flashlight on","flashlight off","টর্চ জ্বালাও","টর্চ বন্ধ করো","टॉर्च चालू","टॉर्च बंद")->{
                if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.CAMERA),12);return}
                val on=!(c.contains("off")||c.contains("বন্ধ")||c.contains("बंद"))
                try{val cm=getSystemService(CAMERA_SERVICE) as CameraManager;val id=cm.cameraIdList.firstOrNull{cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE)==true};if(id==null)"No flashlight" else{cm.setTorchMode(id,on);if(on)"Flashlight on" else "Flashlight off"}}catch(e:Exception){"Flashlight unavailable"}
            }
            c in listOf("volume up","volume down","আওয়াজ বাড়াও","আওয়াজ কমাও")->{
                val up=c.contains("up")||c.contains("বাড়াও");(getSystemService(AUDIO_SERVICE) as AudioManager).adjustStreamVolume(AudioManager.STREAM_MUSIC,if(up)AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,AudioManager.FLAG_SHOW_UI);if(up)"Volume increased" else "Volume decreased"
            }
            c in listOf("camera","ক্যামেরা","ক্যামেরা খোলো")->launch(Intent("android.media.action.IMAGE_CAPTURE"))
            c in listOf("open whatsapp","হোয়াটসঅ্যাপ খোলো","whatsapp খোলো")->app(listOf("com.whatsapp.w4b","com.whatsapp"),"WhatsApp")
            c in listOf("open chrome","ক্রোম খোলো")->app(listOf("com.android.chrome"),"Chrome")
            c=="wifi settings"->launch(Intent(Settings.ACTION_WIFI_SETTINGS))
            c=="bluetooth settings"->launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            c in listOf("settings","সেটিংস","সেটিংস খোলো")->launch(Intent(Settings.ACTION_SETTINGS))
            c in listOf("alarm","অ্যালার্ম","अलार्म")->launch(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            c.startsWith("call ")||c.startsWith("ফোন করো ")->{val n=raw.filter{it.isDigit()||it=='+'};if(n.isBlank())"Say call followed by a phone number" else launch(Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",n,null)))+". Confirm in phone app."}
            c.startsWith("search ")||c.startsWith("সার্চ করো ")->launch(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/search?q="+Uri.encode(raw.substringAfter(" ").trim()))))
            c.startsWith("note ")||c.startsWith("নোট ")->{notes+=(if(notes.isBlank())"" else "\n")+raw.substringAfter(" ");prefs.edit().putString("notes",notes).apply();"Note saved"}
            c in listOf("show notes","নোট দেখাও")->notes.ifBlank{"No saved notes"}
            c in listOf("stop","থামো","रुको")->{wake=false;awaiting=false;tts?.stop();speaking=false;"Stopped"}
            else->null
        }
        if(answer!=null)say(answer) else online(raw)
    }
    private fun online(message:String){
        if(busy){status.text="Request already running";return}
        if(!endpoint.startsWith("https://")){say(reply("সাধারণ কমান্ড প্রস্তুত। অনলাইন AI-এর জন্য Settings-এ provider সংযোগ করুন।","ऑनलाइन AI के लिए सेटिंग्स में provider जोड़ें।","Connect an online AI provider in Settings for this question."));return}
        val target=endpoint;val key=token;val m=model
        val messages=JSONArray().put(JSONObject().put("role","system").put("content","You are Aman, a helpful voice assistant. Reply in "+lang+". You cannot execute device actions or claim to have executed them."))
        for(i in maxOf(0,history.length()-12) until history.length())messages.put(history.getJSONObject(i))
        messages.put(JSONObject().put("role","user").put("content",message))
        busy=true;status.text="NEURAL ENGINE • THINKING"
        thread{
            var success=false
            val answer=try{
                val conn=URL(target).openConnection() as HttpsURLConnection
                try{
                    conn.instanceFollowRedirects=false;conn.requestMethod="POST";conn.connectTimeout=15000;conn.readTimeout=45000;conn.doOutput=true
                    conn.setRequestProperty("Content-Type","application/json")
                    if(key.isNotBlank())conn.setRequestProperty("Authorization","Bearer "+key)
                    conn.outputStream.use{it.write(JSONObject().put("model",m).put("messages",messages).toString().toByteArray(Charsets.UTF_8))}
                    val code=conn.responseCode
                    if(code in 200..299){val a=JSONObject(conn.inputStream.bufferedReader().use{it.readText()}).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");success=true;a}else "AI provider returned HTTP $code"
                }finally{conn.disconnect()}
            }catch(e:Exception){"AI connection failed. Check endpoint, internet and model."}
            runOnUiThread{
                busy=false
                if(success){history.put(JSONObject().put("role","user").put("content",message));history.put(JSONObject().put("role","assistant").put("content",answer));while(history.length()>24)history.remove(0)}
                if(!isFinishing&&!isDestroyed){if(active)say(answer)else{lastText=answer;status.text="Answer ready"}}
            }
        }
    }
    override fun onResume(){super.onResume();active=true;if(wake)handler.postDelayed({listen()},500)}
    override fun onPause(){active=false;stopListening(false);tts?.stop();speaking=false;super.onPause()}
    override fun onDestroy(){handler.removeCallbacksAndMessages(null);stopListening(false);tts?.shutdown();super.onDestroy()}
    inner class Hologram:View(this@MainActivity){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas:Canvas){
            super.onDraw(canvas)
            val cx=width/2f;val cy=height*.44f;val r=minOf(width,height)*.40f;if(r<=0)return
            val t=SystemClock.uptimeMillis()/1000.0
            p.style=Paint.Style.FILL;p.shader=RadialGradient(cx,cy,r*1.35f,intArrayOf(Color.rgb(10,74,110),Color.TRANSPARENT),null,Shader.TileMode.CLAMP);canvas.drawCircle(cx,cy,r*1.35f,p);p.shader=null
            p.style=Paint.Style.STROKE;p.strokeWidth=2f;p.color=Color.rgb(38,155,202)
            canvas.drawCircle(cx,cy,r,p);canvas.drawCircle(cx,cy,r*.86f,p)
            val bounds=RectF(cx-r,cy-r,cx+r,cy+r)
            for(i in 0..5)canvas.drawArc(bounds,(t*20+i*60).toFloat(),39f,false,p)
            canvas.save();canvas.translate(cx,cy);canvas.scale(r/100f,r/100f)
            val head=Path().apply{moveTo(0f,-68f);cubicTo(-45f,-68f,-58f,-35f,-43f,16f);quadTo(-33f,45f,-19f,52f);lineTo(-19f,63f);lineTo(-64f,79f);lineTo(64f,79f);lineTo(19f,63f);lineTo(19f,52f);quadTo(33f,45f,43f,16f);cubicTo(58f,-35f,45f,-68f,0f,-68f);close()}
            p.color=cyan;p.strokeWidth=1.2f;canvas.drawPath(head,p);canvas.save();canvas.clipPath(head);p.color=Color.argb(105,60,200,240);p.strokeWidth=.6f
            for(i in -8..8){canvas.drawLine(i*14f,-90f,i*14f+50f,95f,p);canvas.drawLine(-90f,i*13f,90f,i*13f,p)}
            canvas.restore();p.color=Color.rgb(160,245,255);p.strokeWidth=1.5f
            canvas.drawOval(-32f,-22f,-10f,-15f,p);canvas.drawOval(10f,-22f,32f,-15f,p);canvas.drawLine(0f,-17f,-5f,11f,p);canvas.drawLine(-5f,11f,5f,11f,p)
            val mouth=if(speaking)3f+6f*kotlin.math.abs(kotlin.math.sin(t*11)).toFloat()else 2f
            canvas.drawOval(-15f,26f-mouth,15f,26f+mouth,p);canvas.restore()
            p.style=Paint.Style.FILL;p.color=cyan
            for(i in 0..42){val x=cx+(i-21)*r/24f;val h=(if(listening||speaking||busy)5+20*kotlin.math.abs(kotlin.math.sin(t*8+i*.7))else 4+5*kotlin.math.abs(kotlin.math.sin(i*.6))).toFloat();canvas.drawRect(x,height*.93f-h,x+2f,height*.93f+h,p)}
            if(isShown&&active)postInvalidateDelayed(50)
        }
    }
}
