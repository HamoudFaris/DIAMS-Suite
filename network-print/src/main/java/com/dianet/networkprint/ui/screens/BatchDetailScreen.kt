package com.dianet.networkprint.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dianet.core.db.BatchCardEntity
import com.dianet.core.db.CardBatchEntity
import com.dianet.core.db.DiaCoreContract
import com.dianet.core.db.Money
import com.dianet.core.mikrotik.RouterOsAmbiguousWriteException
import com.dianet.networkprint.runtime.CardGenerator
import com.dianet.networkprint.runtime.CodeCharset
import com.dianet.networkprint.runtime.DiaRuntime
import com.dianet.networkprint.ui.common.*

@Composable
fun BatchDetailScreen(rt: DiaRuntime, batchId: Long, onBack: () -> Unit, onPrint: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    val batches by rt.repo.observeBatches().collectAsState(initial = emptyList())
    val cards by rt.repo.observeCards(batchId).collectAsState(initial = emptyList())
    val op by rt.batchRunner.state.collectAsState()
    val session by rt.session.collectAsState()
    val batch: CardBatchEntity? = batches.firstOrNull { it.id == batchId }

    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var confirmComplete by remember { mutableStateOf(false) }
    var confirmMarkAdded by remember { mutableStateOf<BatchCardEntity?>(null) }
    var confirmReactivate by remember { mutableStateOf<BatchCardEntity?>(null) }

    ScreenFrame("تفاصيل الدفعة", onBack) {
        if (batch == null) { Banner("الدفعة غير موجودة.", Tone.ERROR); return@ScreenFrame }
        val added = cards.count { it.status == DiaCoreContract.CARD_ADDED }
        val failed = cards.count { it.status == DiaCoreContract.CARD_FAILED }
        val unverified = cards.count { it.status == DiaCoreContract.CARD_UNVERIFIED || it.status == DiaCoreContract.CARD_ACTIVATING }
        val remaining = cards.count { it.status == DiaCoreContract.CARD_PENDING || it.status == DiaCoreContract.CARD_USER_ADDED }
        val runningThis = op.running && op.batchId == batchId
        val anyRunning = op.running || rt.removalRunner.state.value.running

        SectionCard {
            Text("${batch.profileName}  •  ${batch.kind}", fontWeight = FontWeight.ExtraBold)
            Text("الحالة: ${batchStatusAr(batch.status)}  •  ${formatDateTime(batch.createdAt)}", fontSize = 13.sp)
            Text("سعر الكرت وقت الإنشاء: ${Money.format(batch.priceCents)}  •  نقطة البيع: ${batch.posName ?: "-"}", fontSize = 13.sp)
            Text("المطلوب ${batch.requestedCount}  •  مضاف $added  •  لم يُضف $remaining  •  فاشل $failed  •  غير مؤكد $unverified", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("الاعتماد المحاسبي: ${accountingStatusAr(batch.accountingStatus)}${if (batch.accountingNote.isNotBlank()) " — ${batch.accountingNote}" else ""}", fontSize = 12.sp)
            if (batch.status != DiaCoreContract.BATCH_COMPLETE && batch.status != DiaCoreContract.BATCH_GENERATED) {
                Banner("لم تكتمل الدفعة: أُضيف $added من ${batch.requestedCount}. الكروت غير المضافة محفوظة هنا ويمكن إضافتها دون تكرار.", Tone.WARN)
            }
        }
        OpProgressCard(op, onCancel = { rt.batchRunner.cancel() }, onDismiss = { rt.batchRunner.acknowledge() })
        if (message.isNotEmpty()) Banner(message, Tone.OK)
        if (error.isNotEmpty()) Banner(error, Tone.ERROR)

        SectionCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("طباعة المضاف ($added)", Modifier.weight(1f), enabled = added > 0) { onPrint(batchId) }
                if (remaining + failed > 0) {
                    PrimaryButton(if (runningThis) "جارٍ الإكمال…" else "إكمال الإضافة (${remaining + failed})", Modifier.weight(1f),
                        enabled = session != null && !anyRunning) { confirmComplete = true }
                }
            }
            if (failed > 0) {
                SecondaryButton("توليد رموز جديدة للكروت الفاشلة بسبب تكرار الاسم", Modifier.fillMaxWidth(), enabled = session != null && !anyRunning && !working) {
                    working = true; error = ""; message = ""
                    scope.launchSafe({ error = it; working = false }) {
                        val remote = rt.router { it.um.existingUsernames() }
                        val local = rt.repo.allKnownUsernames()
                        val bad = cards.filter { it.status == DiaCoreContract.CARD_FAILED }
                        val res = CardGenerator.generate(bad.size, batch.prefix.length + 8, 8, batch.prefix, CodeCharset.DIGITS, true, remote + local)
                        bad.zip(res.cards).forEach { (c, nu) -> rt.repo.replaceCardCodes(c.id, nu.first, nu.second) }
                        rt.repo.recomputeBatch(batchId)
                        message = "ولّدت ${res.cards.size} رمزاً جديداً. اضغط «إكمال الإضافة»."
                        working = false
                    }
                }
            }
        }

        SectionCard(Modifier.weight(1f)) {
            Text("الكروت", fontWeight = FontWeight.ExtraBold)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(cards, key = { it.id }) { c ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${c.username} / ${c.password}", fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                        Text(cardStatusAr(c.status), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    if (c.error.isNotBlank()) Text(c.error, fontSize = 11.sp, color = com.dianet.networkprint.ui.theme.DiaColors.Red)
                    if (c.status == DiaCoreContract.CARD_UNVERIFIED || c.status == DiaCoreContract.CARD_ACTIVATING) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SecondaryButton("اعتبره مفعّلاً (تحققت في الراوتر)", Modifier.weight(1f)) { confirmMarkAdded = c }
                            SecondaryButton("أعد التفعيل", Modifier.weight(1f), enabled = session != null && !anyRunning) { confirmReactivate = c }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    if (confirmComplete) {
        ConfirmDialog("إكمال الإضافة", "سيتحقق التطبيق أولاً من كل كرت في الراوتر ثم يضيف الناقص فقط، دون تكرار الموجود.", "ابدأ",
            onConfirm = {
                confirmComplete = false
                if (!rt.batchRunner.start(batchId)) error = "عملية أخرى جارية على الراوتر."
            }, onDismiss = { confirmComplete = false })
    }
    confirmMarkAdded?.let { c ->
        ConfirmDialog("اعتبار الكرت مفعّلاً", "افتح User Manager وتأكد أن للمستخدم ${c.username} باقة فعّالة قبل المتابعة.", "تأكيد",
            onConfirm = {
                confirmMarkAdded = null
                scope.launchSafe({ error = it }) {
                    rt.repo.markCard(c.id, DiaCoreContract.CARD_ADDED, "", c.routerId)
                    rt.repo.recomputeBatch(batchId)
                }
            }, onDismiss = { confirmMarkAdded = null })
    }
    confirmReactivate?.let { c ->
        ConfirmDialog("إعادة تفعيل الباقة", "إن كانت الباقة مفعّلة أصلاً فسيحصل الزبون على باقة ثانية. تأكد من الراوتر أولاً. هل تتابع؟", "فعّل", danger = true,
            onConfirm = {
                confirmReactivate = null
                scope.launchSafe({ error = it }) {
                    val prof = c.profileOverride.ifBlank { batch?.profileName.orEmpty() }
                    rt.repo.markCard(c.id, DiaCoreContract.CARD_ACTIVATING, "", c.routerId)
                    try {
                        rt.router { it.um.activateProfile(batch?.customer ?: it.customer, c.username, prof) }
                        rt.repo.markCard(c.id, DiaCoreContract.CARD_ADDED, "", c.routerId)
                    } catch (e: RouterOsAmbiguousWriteException) {
                        rt.repo.markCard(c.id, DiaCoreContract.CARD_UNVERIFIED, "انقطع الاتصال أثناء التفعيل", c.routerId)
                        throw e
                    }
                    rt.repo.recomputeBatch(batchId)
                }
            }, onDismiss = { confirmReactivate = null })
    }
}
