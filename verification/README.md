# اختبارات المنطق على JVM (بدون أندرويد)

تختبر طبقة الاتصال بالراوتر ومعالج الدفعات ومولّد الرموز على راوتر RouterOS **وهمي** (fake_ros.py) مع حقن أعطال
(انقطاع قبل/بعد تنفيذ الأمر، انقطاع أثناء القائمة، تعارض أسماء، استئناف بعد إيقاف...).

```
# مترجم Kotlin 2.0.20 (kotlinc) و Python 3
SRC=core-mikrotik-v6/src/main/java/com/dianet/core/mikrotik
kotlinc $SRC/RouterOsClient.kt $SRC/RouterOsTimeParser.kt $SRC/UmModels.kt $SRC/UmApi.kt $SRC/RouterExtrasApi.kt $SRC/CardBatchProcessor.kt verification/Test.kt -include-runtime -d t1.jar
python3 verification/fake_ros.py 18728 &  python3 verification/fake_ros.py 18729 legacy &
java -jar t1.jar 18728 18729
```
ملاحظة: الراوتر الوهمي يحاكي افتراضاتنا عن RouterOS، فلا يغني عن اختبار فعلي على راوتر (انظر docs/TEST_PLAN.md).
