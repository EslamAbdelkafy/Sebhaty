# سبحتي (Sebhaty)

تطبيق أندرويد Native (Kotlin + Jetpack Compose) للسبحة الإلكترونية والأذكار، بواجهة عربية RTL بالكامل، ويعمل أوفلاين تمامًا بدون إنترنت.

## المميزات
- 31 ذكرًا افتراضيًا بالتشكيل الكامل مع إمكانية الإضافة والتعديل والحذف والترتيب.
- لوحة تسبيح بوضع ملء الشاشة مع استجابة فورية عند اللمس (`finger down`) وحماية من لمسات الحواف.
- حفظ تلقائي فوري في الذاكرة وكتابة آمنة على القرص حتى لا يضيع أي عدد.
- إحصائيات يومية وسجل الجلسات، رسم بياني لآخر 7 أيام، مواظبة (Streak) مع يوم إجازة أسبوعي، وشارات الإنجاز.
- تصدير CSV ونسخ احتياطي واستعادة بصيغة JSON.
- تذكيرات أذكار الصباح (ذكي عند أول فتح قفل أو ثابت)، أذكار المساء (حساب الغروب بدون إنترنت بخوارزمية NOAA)، وتذكير المواظبة.

---

## خطوات الرفع على GitHub وبناء الـ APK

1. أنشئ مستودعًا (Repository) جديدًا على GitHub (ليكن الفرع الرئيسي `main`).
2. ارفع جميع ملفات ومجلدات المشروع إلى المستودع مع الحفاظ على المسارات كما هي، وخاصة مجلد:
   `.github/workflows/build-apk.yml`
   يمكنك الرفع عبر Git بالأوامر التالية:
   ```bash
   git init
   git add .
   git commit -m "Initial commit: Sebhaty Android app"
   git branch -M main
   git remote add origin https://github.com/<USERNAME>/<REPO_NAME>.git
   git push -u origin main
   ```
3. بعد الرفع، افتح تبويب **Actions** في صفحة المستودع على GitHub.
4. اختر آخر تشغيل لـ **Build Android APK** وانتظر حتى يكتمل باللون الأخضر.
5. انزل إلى قسم **Artifacts** واضغط على **Sebhaty-Release-APK** لتحميل الملف المضغوط (نسخة Release محسّنة عبر R8 لأفضل أداء وأصغر حجم).
6. فك الضغط عن الملف المحمّل لتجد ملف `app-release.apk`، ثم ثبّته على هاتفك الأندرويد.

---

## نغمات التذكير المخصصة

التطبيق يتضمن بالفعل نغمتين مخصصتين عند اختيار «نغمتي»:
- نغمة أذكار الصباح: `app/src/main/res/raw/adhkar_morning_tone.mp3`
- نغمة أذكار المساء: `app/src/main/res/raw/adhkar_evening_tone.mp3`

وللتذكير العام أو المواظبة عند اختيار «نغمتي»، يمكن اختياريًا إضافة `app/src/main/res/raw/adhkar_tone.mp3` (ويستخدم نغمة النظام كبديل تلقائي عند عدم وجوده).

---

## التحديث المباشر بدون حذف النسخة القديمة (توقيع ثابت)

لتتمكن من تثبيت أي تحديث مستقبلي فوق النسخة الحالية بدون ظهور خطأ `App not installed as package conflicts with an existing package`:
1. أنشئ ملف Keystore مرة واحدة على جهازك:
   ```bash
   keytool -genkey -v -keystore sebhaty.jks -keyalg RSA -keysize 2048 -validity 10000 -alias sebhaty -storepass sebhaty123 -keypass sebhaty123 -dname "CN=Sebhaty,O=Sebhaty,C=EG"
   ```
2. حوّل الملف إلى Base64:
   - على Linux/macOS: `base64 -w 0 sebhaty.jks` (أو `base64 -i sebhaty.jks`)
   - على Windows PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("sebhaty.jks"))`
3. في مستودع GitHub: افتح **Settings ← Secrets and variables ← Actions ← New repository secret**:
   - أضف Secret باسم `SEBHATY_KEYSTORE_BASE64` وضع بداخله نص الـ Base64.
   - *(اختياري إذا غيّرت كلمة المرور أو الـ Alias)* أضف: `SEBHATY_STORE_PASSWORD`، `SEBHATY_KEY_ALIAS`، `SEBHATY_KEY_PASSWORD`.
4. احتفظ بملف `sebhaty.jks` في مكان آمن على جهازك. بعد تثبيت أول نسخة موقعة به، ستعمل جميع التحديثات القادمة مباشرة فوق التطبيق بدون حذفه!

