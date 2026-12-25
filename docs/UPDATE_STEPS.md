# خطوات التحديث (ويندوز PowerShell)

## 0) نسخة احتياطية من الحالة الحالية قبل أي شيء
```
cd C:\path\to\DIAMS-Suite          # مجلد المستودع على جهازك (أو git clone إن لم يكن موجوداً)
git status
git checkout -b backup/before-v1.1.0
git push origin backup/before-v1.1.0
git checkout main
git tag v1.0.0-before-update
git push origin v1.0.0-before-update
```
هكذا تبقى النسخة القديمة محفوظة كفرع ووسم، ويمكنك الرجوع إليها دائماً.

## 1) تطبيق الملفات الجديدة
فك ضغط DIAMS-Suite-v1.1.0.zip في مجلد مؤقت، ثم احذف كل محتويات مجلد المستودع **عدا مجلد `.git`** وانسخ محتويات الملف المضغوط مكانها.
(لا تحذف `.git`.) مثال:
```
Get-ChildItem -Force | Where-Object { $_.Name -ne ".git" } | Remove-Item -Recurse -Force
Copy-Item -Recurse -Force "C:\temp\DIAMS-Suite\*" .
```

## 2) رفع التعديلات على فرع منفصل وتجربة البناء قبل الدمج
```
git checkout -b feature/v1.1.0
git add -A
git commit -m "v1.1.0: fix build, safe batch engine, archives, integration, QR sizing"
git push -u origin feature/v1.1.0
```
سيبني GitHub Actions تلقائياً (فروع feature/** مفعّلة). افتح تبويب Actions وانتظر النتيجة.
- نجح البناء: نزّل التطبيقات من Artifacts (DiaUMS-MOBILE-debug-apk و Management-Accounting-debug-apks).
- فشل: انسخ لي أول 40 سطراً من خطوة Build Debug APKs، وأصلحه معك، **والنسخة القديمة في main ما زالت سليمة**.

## 3) بعد نجاح اختبارك (docs/TEST_PLAN.md) ادمج
```
git checkout main
git merge feature/v1.1.0
git push origin main
git tag v1.1.0
git push origin v1.1.0
```

## الرجوع للنسخة القديمة عند الحاجة
```
git checkout main
git reset --hard v1.0.0-before-update
git push --force-with-lease origin main
```
