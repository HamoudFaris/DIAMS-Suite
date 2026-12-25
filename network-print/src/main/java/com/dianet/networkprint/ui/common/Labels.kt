package com.dianet.networkprint.ui.common

import com.dianet.core.db.DiaCoreContract

fun batchStatusAr(s: String): String = when (s) {
    DiaCoreContract.BATCH_GENERATED -> "مولّدة (لم تُرسل)"
    DiaCoreContract.BATCH_ADDING -> "قيد الإضافة / متوقفة"
    DiaCoreContract.BATCH_INCOMPLETE -> "غير مكتملة"
    DiaCoreContract.BATCH_COMPLETE -> "مكتملة"
    DiaCoreContract.BATCH_CANCELLED -> "ملغاة"
    else -> s
}

fun cardStatusAr(s: String): String = when (s) {
    DiaCoreContract.CARD_PENDING -> "لم يُضف"
    DiaCoreContract.CARD_USER_ADDED -> "أُنشئ ولم تُفعّل الباقة"
    DiaCoreContract.CARD_ACTIVATING -> "التفعيل غير مؤكد"
    DiaCoreContract.CARD_ADDED -> "مضاف"
    DiaCoreContract.CARD_FAILED -> "فشل"
    DiaCoreContract.CARD_UNVERIFIED -> "غير مؤكد"
    else -> s
}

fun accountingStatusAr(s: String): String = when (s) {
    DiaCoreContract.ACC_PENDING -> "بانتظار الاعتماد"
    DiaCoreContract.ACC_APPROVED -> "معتمدة"
    DiaCoreContract.ACC_REJECTED -> "مرفوضة"
    else -> s
}

fun dispositionAr(s: String): String = when (s) {
    DiaCoreContract.DISP_SOLD -> "مبيع"
    DiaCoreContract.DISP_RETURNED -> "مرتجع"
    DiaCoreContract.DISP_LOSS -> "خسارة"
    else -> "غير محدد"
}

fun expiredCategoryAr(s: String): String = when (s) {
    DiaCoreContract.EXP_VALIDITY -> "انتهت المدة"
    DiaCoreContract.EXP_DATA -> "انتهى الحجم"
    DiaCoreContract.EXP_TIME -> "انتهى وقت الاستخدام"
    else -> s
}
