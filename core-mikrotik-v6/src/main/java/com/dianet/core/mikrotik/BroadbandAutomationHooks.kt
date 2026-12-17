package com.dianet.core.mikrotik

interface TelegramBotGateway {
    suspend fun testWebhookConnection(botToken: String, webhookUrl: String): Boolean
}

interface PaymentNotificationListener {
    fun parsePaymentNotification(rawMessage: String, regexPattern: String): ParsedPaymentEvent?
}

data class ParsedPaymentEvent(
    val subscriberAccount: String,
    val amountPaid: Double,
    val referenceId: String
)