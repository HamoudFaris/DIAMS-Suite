# قاعدة بيانات DiaUMS MOBILE (diams_core.db) وكيف تقرأها التطبيقات الأخرى

**المالك الوحيد:** تطبيق الطباعة `com.dianet.networkprint`. هو من ينشئ القاعدة ويكتب فيها.
تطبيقا الإدارة والمحاسبة **لا يفتحان قاعدة بيانات** إطلاقاً، بل يقرآن عبر ContentProvider:

```
content://com.dianet.networkprint.coreprovider/<table>
الصلاحية: com.dianet.diams.permission.CORE_DB  (signature: يجب أن تكون التطبيقات الثلاثة موقّعة بنفس المفتاح)
```
في الكود: `CoreProviderClient(context)` من وحدة core-database:
`query(table, selection, args, order)`, `observe(table){...}` (تحديث فوري عند تغيّر البيانات),
`setBatchAccounting(id, status, note)`, `setBatchDistributor(id, name)`, `setDisposition(table, id, disp, note)`.
الجداول القابلة للقراءة: `card_batches, batch_cards, print_jobs, expired_cards_archive, deleted_cards_archive, card_sales, daily_sales_archive, operation_log, points_of_sale`.
الأعمدة القابلة للتعديل من التطبيقات الأخرى فقط: `card_batches.accountingStatus/accountingNote/distributorName` و`disposition/dispositionNote` في جدولي المنتهية والمحذوفة. أي شيء آخر ممنوع.
جداول **غير مكشوفة** (لحماية الأسرار): `router_login_history` (كلمات مرور الراوتر مشفّرة بـ Android Keystore) و`broadband_automation_config` و`print_templates`.

المال يُخزَّن بوحدة صغرى: `priceCents = السعر × 100` (Long). استخدم `Money.format()`.
التواريخ: millis منذ 1970 (UTC).

## الجداول

| الجدول | الغرض | أهم الأعمدة |
|---|---|---|
| `card_batches` | كل عملية توليد/إضافة (دفعة). تُحفظ **قبل** الإرسال للراوتر | id, batchUid, kind (UM/RESTORE/HOTSPOT/BROADBAND), profileName, **priceCents** (السعر وقت الإنشاء), requestedCount, addedCount, failedCount, posName, status (GENERATED/ADDING/INCOMPLETE/COMPLETE/CANCELLED), **accountingStatus** (PENDING_APPROVAL/APPROVED/REJECTED), accountingNote, distributorName, createdAt, completedAt |
| `batch_cards` | كروت كل دفعة وحالة كل كرت | batchId, username, password, **status** (PENDING/USER_ADDED/ACTIVATING/ADDED/FAILED/UNVERIFIED), error, routerId, addedAt, printCount, profileOverride |
| `print_jobs` | كل طباعة PDF (جدول مستقل) | batchId, pdfFileName, pdfPath, cardCount, templateName, source, printedAt |
| `expired_cards_archive` | كروت انتهت (مدة/حجم/وقت) مع الرصيد المتبقي | username, password, profileName, priceCents, category (VALIDITY/DATA/TIME), usedBytes, limitBytes, remainingBytes, uptime*, removalStatus (PENDING/REMOVED/SKIPPED), **disposition** (UNDECIDED/SOLD/RETURNED/LOSS), restoredAt |
| `deleted_cards_archive` | كروت محذوفة يدوياً (قابلة للاستعادة) | نفس الأعمدة + reason, wasUsed, kind |
| `card_sales` | دفتر المبيعات: صف لكل كرت عند أول استخدام (أو تجديد) | username, batchId, profileName, **priceCents**, priceSource (BATCH/PROFILE/RENEWAL), posName, firstUseAt, download/uploadBytes, port. مفتاح فريد (username, firstUseAt) |
| `daily_sales_archive` | ملخصات الفترات المحفوظة | dateKey (فريد), uniqueCardsCount, totalRevenueCents, port/profileBreakdownJson |
| `operation_log` | سجل تدقيق لكل عملية | type, summary, detail, createdAt |
| `points_of_sale` | نقاط البيع | name (فريد) |

## تدفق القرارات المحاسبية
1. تطبيق الطباعة ينشئ الدفعة ← `accountingStatus = PENDING_APPROVAL`.
2. تطبيق المحاسبة يرى الدفعة فوراً (ContentObserver) ويعتمدها أو يرفضها ويضع اسم الموزّع.
3. عند حذف/انتهاء كروت تُكتب في الأرشيف بـ `disposition = UNDECIDED`؛ تطبيق الإدارة يحدد: مبيع / مرتجع / خسارة.

## قواعد تحديث القاعدة دون فقدان البيانات
- لا تستخدم `fallbackToDestructiveMigration` أبداً.
- عند تغيير أي جدول: ارفع `version` في `DiaCoreDatabase` وأضف `Migration` في `MIGRATIONS` وأضف ملف المخطط الناتج (core-database/schemas) إلى git.
- وقّع كل النسخ بنفس المفتاح (docs/SIGNING.md) حتى يُثبَّت التحديث فوق القديم وتبقى البيانات.
