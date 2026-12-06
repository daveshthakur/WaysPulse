package com.example.data.billing

import android.app.Activity

/**
 * Payment gateway contract structured for Razorpay Checkout + server-side verification.
 *
 * Production Razorpay flow (to plug in once backend is deployed):
 * 1. Client requests backend Cloud Function `createRazorpayOrder(uid, tierId)` -> receives `order_id`.
 * 2. Client invokes Razorpay Android SDK `Checkout.open(activity, options)` with `order_id` and `BillingConfig`.
 * 3. On Razorpay `onPaymentSuccess(razorpayPaymentId, paymentData)`, client sends `(orderId, paymentId, signature)`
 *    to backend Cloud Function `verifyRazorpayPayment`, or Razorpay webhook verifies HMAC-SHA256 signature.
 * 4. Server (Admin SDK) updates `users/{uid}` with `plan: "pro"` and `proUntil: Timestamp` — client NEVER writes `proUntil`.
 */
data class CheckoutOrderRequest(
    val userId: String,
    val userEmail: String?,
    val tier: PricingTier
)

data class ServerPaymentConfirmation(
    val orderId: String,
    val paymentId: String,
    val signature: String
)

sealed interface CheckoutOutcome {
    /** Payments are not yet enabled; open the "Payments launching soon" waitlist screen. */
    data class LaunchingSoon(val tier: PricingTier) : CheckoutOutcome
    /** Reserved for live Razorpay integration after server verifies signature and writes `proUntil`. */
    data class VerifiedByServer(val confirmation: ServerPaymentConfirmation) : CheckoutOutcome
    data class Failed(val reason: String) : CheckoutOutcome
}

interface PaymentGateway {
    val isLiveCheckoutEnabled: Boolean

    suspend fun startCheckout(
        activity: Activity?,
        request: CheckoutOrderRequest
    ): CheckoutOutcome
}

/**
 * Pre-launch Razorpay stub that NEVER fakes a purchase.
 * Replace this implementation with `RazorpayPaymentGateway` once your server order/webhook endpoints are live.
 */
class RazorpayCheckoutStub : PaymentGateway {
    override val isLiveCheckoutEnabled: Boolean = false

    override suspend fun startCheckout(
        activity: Activity?,
        request: CheckoutOrderRequest
    ): CheckoutOutcome {
        return CheckoutOutcome.LaunchingSoon(tier = request.tier)
    }
}
