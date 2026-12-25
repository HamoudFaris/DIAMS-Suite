# التوقيع الثابت للتطبيقات (مهم جداً)

بدون مفتاح ثابت يوقّع GitHub Actions كل نسخة بمفتاح عشوائي جديد، فلا يمكن تثبيت التحديث فوق القديم (تضطر لحذف التطبيق وتخسر
الأرشيف المحلي) ولا تعمل صلاحية التكامل بين التطبيقات الثلاثة. الحل: مفتاح واحد تنشئه مرة واحدة وتحتفظ به.

## 1) إنشاء المفتاح (على حاسوبك، مرة واحدة)
(يتطلب JDK. على ويندوز افتح PowerShell)
```
keytool -genkeypair -v -keystore diams.jks -alias diams -keyalg RSA -keysize 2048 -validity 36500
```
سيسألك عن كلمة مرور المخزن وكلمة مرور المفتاح (يمكن أن تكونا واحدة). **احتفظ بالملف وكلمات المرور في مكان آمن ونسخة احتياطية؛
إن ضاع المفتاح لن تستطيع تحديث التطبيق فوق النسخة المثبتة.** لا ترفع diams.jks إلى GitHub.

## 2) تحويل الملف إلى نص
PowerShell:
```
[Convert]::ToBase64String([IO.File]::ReadAllBytes("diams.jks")) | Set-Clipboard
```
(ينسخ النص إلى الحافظة.)

## 3) إضافة Secrets في GitHub
المستودع ← Settings ← Secrets and variables ← Actions ← New repository secret، أضف:
- `DIAMS_KEYSTORE_B64` = النص المنسوخ
- `DIAMS_KEYSTORE_PASSWORD` = كلمة مرور المخزن
- `DIAMS_KEY_ALIAS` = diams
- `DIAMS_KEY_PASSWORD` = كلمة مرور المفتاح

بعدها كل بناء يوقّع التطبيقات الثلاثة بنفس المفتاح، ويرتفع `versionCode` تلقائياً برقم التشغيل (GITHUB_RUN_NUMBER).

**أنصح بجعل المستودع Private**: الكود يحتوي أسماء الصلاحيات ومنطق عملك.
