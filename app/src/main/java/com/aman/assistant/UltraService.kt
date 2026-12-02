package com.aman.assistant

import android.app.*
import android.content.*
import android.os.*
import android.speech.*
import android.speech.tts.*
import android.media.AudioManager
import android.hardware.camera2.CameraManager
import android.provider.Settings
import android.provider.AlarmClock
import android.net.Uri
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.json.JSONObject
import java.net.URL
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.util.Locale
import kotlin.concurrent.thread

class UltraService:Service(),RecognitionListener,TextToSpeech.OnInitListener{
    companion object{@Volatile var state="NOT ACTIVE";@Volatile var last="Enable the assistant once";@Volatile var instance:UltraService?=null}
    private val handler=Handler(Looper.getMainLooper())
    private val prefs by lazy{getSharedPreferences("ultra",MODE_PRIVATE)}
    private var sr:SpeechRecognizer?=null
    private var tts:TextToSpeech?=null
    private var ready=false
    private var running=false
    private var speaking=false
    private var waiting=false
    private var busy=false
    private var attempts=0
    private var lang="bn-IN"
    private var started=false
    private var recognizerEpoch=0
    private var voiceFallback=false
    override fun onBind(i:Intent?)=null
    override fun onCreate(){super.onCreate();instance=this;tts=TextToSpeech(this,this)}
    override fun onStartCommand(i:Intent?,flags:Int,id:Int):Int{
        if(i?.action=="STOP"){prefs.edit().putBoolean("enabled",false).apply();stopSelf();return START_NOT_STICKY}
        if(started)return START_NOT_STICKY
        val nm=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("aman_active","AMAN listening status",NotificationManager.IMPORTANCE_LOW))
        val pi=PendingIntent.getActivity(this,1,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop=PendingIntent.getService(this,2,Intent(this,UltraService::class.java).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n=Notification.Builder(this,"aman_active").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("AMAN • Hands-free").setContentText("Microphone service enabled • Say Hey Aman").setContentIntent(pi).setOngoing(true).addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Stop",stop).build()).build()
        try{startForeground(301,n)}catch(e:Exception){state="Microphone permission or service unavailable";stopSelf();return START_NOT_STICKY}
        started=true;running=true;state="STANDBY • SAY HEY AMAN";lang=prefs.getString("lang","bn-IN")?:"bn-IN";schedule(500);return START_NOT_STICKY
    }
    override fun onInit(code:Int){
        ready=code==TextToSpeech.SUCCESS
        if(ready)tts?.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
            override fun onStart(id:String?){}
            override fun onDone(id:String?){handler.post{speaking=false;schedule(400)}}
            @Deprecated("Deprecated in Java") override fun onError(id:String?){handler.post{speaking=false;schedule(700)}}
        })
    }
    private fun schedule(ms:Long){handler.removeCallbacks(next);if(running&&!speaking&&!busy)handler.postDelayed(next,ms)}
    private val next=Runnable{listen()}
    private fun listen(){
        if(!running||speaking||busy)return
        lang=prefs.getString("lang","bn-IN")?:"bn-IN"
        if(!SpeechRecognizer.isRecognitionAvailable(this)){state="Speech recognition service unavailable";return}
        try{
            sr?.destroy()
            sr=if(Build.VERSION.SDK_INT>=31&&SpeechRecognizer.isOnDeviceRecognitionAvailable(this)&&!voiceFallback)SpeechRecognizer.createOnDeviceSpeechRecognizer(this) else SpeechRecognizer.createSpeechRecognizer(this)
            sr?.setRecognitionListener(this)
            val intent=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply{
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE,lang)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,3)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,false)
                if(Build.VERSION.SDK_INT>=34)putExtra("android.speech.extra.ENABLE_LANGUAGE_DETECTION",true)
            }
            sr?.startListening(intent)
        }catch(e:Exception){state="Voice service retry";schedule(3000)}
    }
    override fun onReadyForSpeech(b:Bundle?){state=if(waiting)"LISTENING • COMMAND" else "STANDBY • HEY AMAN"}
    override fun onBeginningOfSpeech(){}
    override fun onRmsChanged(v:Float){}
    override fun onBufferReceived(b:ByteArray?){}
    override fun onEndOfSpeech(){}
    override fun onPartialResults(b:Bundle?){}
    override fun onEvent(t:Int,b:Bundle?){}
    override fun onError(e:Int){
        if(!running||speaking||busy)return
        attempts=(attempts+1).coerceAtMost(8)
        if(e==12||e==13||e==5||e==3)voiceFallback=true
        if(e==9){state="Microphone permission denied";return}
        if(waiting&&attempts>3)waiting=false
        state=if(e==12||e==13)"Voice language fallback" else "STANDBY • VOICE RETRY"
        schedule(if(e==8||e==10)3500 else if(attempts>4)2500 else 850)
    }
    override fun onResults(b:Bundle?){
        if(!running||speaking||busy)return
        attempts=0
        val options=b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        val wake=Regex("(?i)hey[ ,]*am[ao]n|হে আমান|হেই আমান|হে আমন|हे अमन|हे अमान|হেই আমন|ও আমান")
        val heard=if(waiting)options.firstOrNull().orEmpty() else options.firstOrNull{wake.containsMatchIn(it)}.orEmpty()
        if(heard.isBlank()){schedule(350);return}
        if(heard.any{it in '\u0980'..'\u09ff'})lang="bn-IN" else if(heard.any{it in '\u0900'..'\u097f'})lang="hi-IN" else if(heard.any{it in 'a'..'z'||it in 'A'..'Z'})lang="en-IN"
        val cmd=wake.replace(heard,"").trim()
        if(cmd.isEmpty()){waiting=true;say(local("হ্যাঁ, বলুন। আমি শুনছি।","जी, बताइए। मैं सुन रही हूँ।","Yes, I am listening."));return}
        waiting=false;last="You: "+cmd;command(cmd)
    }
    private fun local(b:String,h:String,e:String)=when(lang){"bn-IN"->b;"hi-IN"->h;else->e}
    private fun say(s:String){
        last=s;state="AMAN • RESPONSE"
        if(!ready){schedule(500);return}
        val engine=tts?:return
        if(engine.setLanguage(Locale.forLanguageTag(lang))<0){state="Voice unavailable • see text";schedule(500);return}
        val female=engine.voices?.firstOrNull{it.locale.language==Locale.forLanguageTag(lang).language&&it.name.contains("female",true)}
        if(female!=null)engine.voice=female
        speaking=true
        if(engine.speak(s.take(1800),TextToSpeech.QUEUE_FLUSH,null,"u"+SystemClock.uptimeMillis())!=TextToSpeech.SUCCESS){speaking=false;schedule(500)}
    }
    private fun launch(intent:Intent,name:String){
        if(UltraAccess.instance?.launch(intent)==true)say(local(name+" খুলছি",name+" खोल रही हूँ","Opening "+name))
        else{
            val nm=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel("aman_actions","AMAN actions",NotificationManager.IMPORTANCE_DEFAULT))
            val pi=PendingIntent.getActivity(this,33,intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            nm.notify(302,Notification.Builder(this,"aman_actions").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("Open "+name).setContentText("Tap to open; screen control permission is not available").setContentIntent(pi).setAutoCancel(true).build())
            say(local("স্ক্রিন নিয়ন্ত্রণ অনুমতি নেই। নোটিফিকেশন থেকে খুলুন।","स्क्रीन अनुमति नहीं है। सूचना से खोलें।","Screen control permission unavailable. Open from notification."))
        }
    }
    private fun app(pkg:String,name:String,alt:String=""){
        val i=packageManager.getLaunchIntentForPackage(pkg)?:if(alt.isNotEmpty())packageManager.getLaunchIntentForPackage(alt)else null
        if(i==null)say(name+" unavailable")else launch(i,name)
    }
    private fun command(s:String){
        if((getSystemService(KEYGUARD_SERVICE) as KeyguardManager).isDeviceLocked){say(local("প্রথমে ফোন আনলক করুন।","पहले फोन अनलॉक करें।","Please unlock your phone first."));return}
        val q=s.lowercase(Locale.ROOT)
        fun has(vararg a:String)=a.any{q.contains(it)}
        try{when{
            has("stop listening","ঘুমিয়ে যাও","শোনা বন্ধ","सुनना बंद")->{prefs.edit().putBoolean("enabled",false).apply();stopSelf()}
            has("auto reply off","অটো রিপ্লাই বন্ধ","অটোমেটিক রিপ্লাই বন্ধ","ऑटो रिप्लाई बंद")->{prefs.edit().putBoolean("auto",false).apply();say("WhatsApp auto reply off")}
            has("auto reply on","অটো রিপ্লাই চালু","অটোমেটিক রিপ্লাই চালু","ऑटो रिप्लाई चालू")->{prefs.edit().putBoolean("auto",true).apply();say("Business FAQ auto reply on, if notification permission is granted")}
            has("news","খবর","নিউজ","समाचार","खबर")->{fetchNews(has("world","বিশ্ব","পৃথিবী","दुनिया"),has("bengal","বাংলা","মালদা","west bengal","पश्चिम बंगाल"))}
            has("weather","আবহাওয়া","আবহাওয়া","বৃষ্টি","मौसम","बारिश")->fetchWeather(has("tomorrow","আগামীকাল","কালকে","कल"))
            has("time","সময়","সময়","समय")->say(local("এখন সময় ","अभी समय ","The time is ")+java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT,Locale.forLanguageTag(lang)).format(java.util.Date()))
            has("date","তারিখ","तारीख")->say(java.text.DateFormat.getDateInstance(java.text.DateFormat.FULL,Locale.forLanguageTag(lang)).format(java.util.Date()))
            has("battery","ব্যাটারি","बैटरी")->say("Battery "+(getSystemService(BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)+" percent")
            has("torch","টর্চ","flashlight","टॉर्च")->{val cm=getSystemService(CAMERA_SERVICE) as CameraManager;val id=cm.cameraIdList.firstOrNull{cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE)==true};if(id!=null){val on=!has("off","বন্ধ","बंद");cm.setTorchMode(id,on);say(if(on)"Torch on" else "Torch off")}else say("Torch unavailable")}
            has("volume","আওয়াজ","আওয়াজ","ভলিউম","आवाज़","वॉल्यूम")->{val a=getSystemService(AUDIO_SERVICE) as AudioManager;a.adjustStreamVolume(AudioManager.STREAM_MUSIC,if(has("down","কম","कम"))AudioManager.ADJUST_LOWER else AudioManager.ADJUST_RAISE,AudioManager.FLAG_SHOW_UI);say("Volume adjusted")}
            has("go back","আগের পেজ","ব্যাক","पीछे")->{say(if(UltraAccess.instance?.back()==true)"Back" else "Screen permission required")}
            has("scroll down","নিচে স্ক্রল","नीचे स्क्रॉल")->{say(if(UltraAccess.instance?.scroll(true)==true)"Scrolling down" else "Scroll unavailable")}
            has("scroll up","উপরে স্ক্রল","ऊपर स्क्रॉल")->{say(if(UltraAccess.instance?.scroll(false)==true)"Scrolling up" else "Scroll unavailable")}
            has("home screen","হোম স্ক্রিন","होम स्क्रीन")->{say(if(UltraAccess.instance?.home()==true)"Home" else "Screen permission required")}
            has("lock phone","ফোন লক","फोन लॉक")->{say(if(UltraAccess.instance?.lock()==true)"Locking" else "Screen permission required")}
            has("read whatsapp","মেসেজ পড়ে","মেসেজ পড়ে","मैसेज पढ़")->{say(UltraMessages.latest()?.let{it}?:local("নতুন অনুমোদিত মেসেজ নেই।","कोई नया संदेश नहीं।","No available new message."))}
            has("whatsapp","হোয়াটসঅ্যাপ","হোয়াটসঅ্যাপ","হোয়াটস আপ","व्हाट्सएप","व्हाट्सऐप")->app("com.whatsapp","WhatsApp","com.whatsapp.w4b")
            has("youtube","ইউটিউব","यूट्यूब")->app("com.google.android.youtube","YouTube")
            has("billing","বিলিং")->launch(Intent(Intent.ACTION_VIEW,Uri.parse("https://bikionlineservicecenter.github.io/")),"Billing")
            has("camera","ক্যামেরা","कैमरा")->launch(Intent("android.media.action.IMAGE_CAPTURE"),"Camera")
            has("call","ফোন কর","কল কর","कॉल")->{val num=Regex("[+0-9][0-9 -]{5,17}").find(q)?.value.orEmpty();launch(Intent(Intent.ACTION_DIAL,Uri.parse("tel:"+num.replace(" ",""))),"Phone dialer")}
            has("alarm","অ্যালার্ম","अलार्म")->launch(Intent(AlarmClock.ACTION_SET_ALARM),"Alarm")
            has("settings","সেটিংস","सेटिंग")->launch(Intent(Settings.ACTION_SETTINGS),"Settings")
            has("search","সার্চ","খুঁজে","खोज")->{val query=q.replace(Regex("search|সার্চ|খুঁজে|খোঁজো|खोज"),"").trim();launch(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/search?q="+URLEncoder.encode(query,"UTF-8"))),"Search")}
            has("hello","হ্যালো","কেমন আছ","how are you","नमस्ते","कैसे हो")->say(local("আমি ভালো আছি। বলুন কী করতে পারি?","मैं ठीक हूँ। बताइए क्या करूँ?","I am fine. How can I help?"))
            else->say(local("এই নির্দেশটি এখনো সমর্থিত নয়। আমি খবর, আবহাওয়া ও ফোনের সাধারণ কাজ করতে পারি।","यह निर्देश अभी उपलब्ध नहीं है।","This command is not supported yet. Try news, weather or phone controls."))
        }}catch(e:Exception){say(local("কাজটি করা গেল না। অনুমতি বা পরিষেবা পরীক্ষা করুন।","काम नहीं हो पाया।","Could not complete the action. Check permissions or service."))}
    }
    private fun read(url:String):String{val c=URL(url).openConnection() as HttpURLConnection;return try{c.connectTimeout=6000;c.readTimeout=8000;c.setRequestProperty("User-Agent","AMAN Ultra Android");c.inputStream.bufferedReader().use{it.readText()}}finally{c.disconnect()}}
    private fun fetchNews(world:Boolean,bengal:Boolean){
        busy=true;state="FETCHING LIVE NEWS";last="Searching news feeds…"
        val l=lang
        thread{val result=try{
            val hl=when(l){"bn-IN"->"bn";"hi-IN"->"hi";else->"en"}
            val query=if(bengal)"West Bengal" else if(world)"world news" else "India news"
            val url="https://news.google.com/rss/search?q="+URLEncoder.encode(query+" when:1d","UTF-8")+"&hl="+hl+"-IN&gl=IN&ceid=IN:"+hl
            val p=Xml.newPullParser();p.setInput(read(url).reader());val items=mutableListOf<String>();var inside=false
            while(p.eventType!=XmlPullParser.END_DOCUMENT&&items.size<5){if(p.eventType==XmlPullParser.START_TAG){if(p.name=="item")inside=true else if(inside&&p.name=="title")items.add(p.nextText())}else if(p.eventType==XmlPullParser.END_TAG&&p.name=="item")inside=false;p.next()}
            if(items.isEmpty())"No current headlines found." else local("সাম্প্রতিক সংবাদ শিরোনাম। ","ताज़ा समाचार शीर्षक। ","Recent news headlines. ")+items.joinToString(". ")
        }catch(e:Exception){local("এখন সংবাদ পাওয়া যাচ্ছে না।","समाचार अभी उपलब्ध नहीं हैं।","News feed unavailable right now.")}
        handler.post{busy=false;if(running)say(result)}}
    }
    private fun fetchWeather(tomorrow:Boolean){
        busy=true;state="FETCHING WEATHER";val city=prefs.getString("city","Malda")?:"Malda"
        thread{val result=try{
            val g=JSONObject(read("https://geocoding-api.open-meteo.com/v1/search?name="+URLEncoder.encode(city,"UTF-8")+"&count=5&language=en"))
            val arr=g.getJSONArray("results");var a=arr.getJSONObject(0);for(i in 0 until arr.length()){val v=arr.getJSONObject(i);if(v.optString("country_code")=="IN"){a=v;break}}
            val w=JSONObject(read("https://api.open-meteo.com/v1/forecast?latitude="+a.getDouble("latitude")+"&longitude="+a.getDouble("longitude")+"&current=temperature_2m,relative_humidity_2m&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=2"))
            val d=w.getJSONObject("daily");val i=if(tomorrow)1 else 0
            val low=d.getJSONArray("temperature_2m_min").getDouble(i);val high=d.getJSONArray("temperature_2m_max").getDouble(i);val rain=d.getJSONArray("precipitation_probability_max").optInt(i,-1)
            val n=a.getString("name");val current=w.getJSONObject("current").getDouble("temperature_2m")
            local(n+"। "+(if(tomorrow)"আগামীকাল" else "আজ")+" সর্বনিম্ন "+low+" এবং সর্বোচ্চ "+high+" ডিগ্রি। বৃষ্টির সম্ভাবনা "+rain+" শতাংশ।",n+"। न्यूनतम "+low+" और अधिकतम "+high+" डिग्री। बारिश की संभावना "+rain+" प्रतिशत।",n+". "+(if(tomorrow)"Tomorrow" else "Today, currently "+current+" degrees.")+" Low "+low+", high "+high+" degrees. Rain chance "+rain+" percent.")
        }catch(e:Exception){local("আবহাওয়ার তথ্য এখন পাওয়া যাচ্ছে না।","मौसम अभी उपलब्ध नहीं है।","Weather unavailable right now.")}
        handler.post{busy=false;if(running)say(result)}}
    }
    override fun onDestroy(){running=false;started=false;handler.removeCallbacksAndMessages(null);sr?.destroy();tts?.stop();tts?.shutdown();instance=null;state="STOPPED";stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy()}
}