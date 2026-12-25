# DIAMS-Suite v1.1.0

ثلاثة تطبيقات أندرويد لشبكات MikroTik RouterOS v6 (User Manager 5 + RADIUS على نفس الراوتر):

| التطبيق | الحزمة | الدور |
|---|---|---|
| **DiaUMS MOBILE** (`network-print`) | com.dianet.networkprint | مستقل بالكامل. يضيف/يدير/يطبع الكروت ويملك قاعدة البيانات |
| **DiaNet Management** (`management-app`) | com.dianet.management | يقرأ قاعدة الطباعة ويحدد مصير الكروت المؤرشفة (مبيع/مرتجع/خسارة) |
| **DiaNet Accounting** (`accounting-app`) | com.dianet.accounting | يعتمد الدفعات للموزعين ويعرض الملخص المالي |

الوحدات: `core-mikrotik-v6` (بروتوكول RouterOS + معالج الدفعات) و`core-database` (Room + العقد + ContentProvider).

أهم ضمانات الموثوقية: docs/DATABASE.md، التوقيع: docs/SIGNING.md، التحديث: docs/UPDATE_STEPS.md، الاختبار: docs/TEST_PLAN.md.
