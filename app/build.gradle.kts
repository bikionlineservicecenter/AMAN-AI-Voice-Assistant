plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android { namespace = "com.aman.assistant"; compileSdk = 35
 defaultConfig { applicationId = "com.aman.assistant.ultra31"; minSdk = 26; targetSdk = 35; versionCode = 31; versionName = "3.1" }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}