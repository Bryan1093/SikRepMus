package com.example.sikrepmus.billing

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

const val PRO_PRODUCT_ID = "sikrepmus_pro_unlocker"

enum class ProFeature(val title: String, val subtitle: String) {
    PARAMETRIC_EQ("EQ Paramétrico + Curva en Vivo", "Frecuencia libre, Factor Q y filtros Shelf"),
    TONE_HIFI("Modo Amplificador Hi-Fi + Perfiles por Dispositivo", "Perillas Graves/Agudos, Balance, Mono y perfil Parlante/Cable/BT"),
    PRO_PRESETS("+42 Presets Audiófilos (52 en total)", "Perfiles por género, auricular, estudio y ambiente"),
    PRO_VISUALIZERS("+50 Efectos Visuales GPU y Anillo de Espectro", "Shaders OpenGL ES + Anillo circular (Barras, Ondas, Puntos, Expansivas)"),
    CUSTOM_PLAYER("Personalización Pro y Temas Estacionales", "4 barras de progreso Pro, animaciones de portada, vibración en graves y temas")
}

object ProManager {
    private const val PREFS_NAME = "sikrepmus_pro_prefs"
    private const val KEY_PRO_UNLOCKED = "pro_unlocked"

    private val _isPro = MutableStateFlow(false)
    val isPro: StateFlow<Boolean> = _isPro.asStateFlow()

    private val _formattedPrice = MutableStateFlow<String?>(null)
    val formattedPrice: StateFlow<String?> = _formattedPrice.asStateFlow()

    private var prefs: SharedPreferences? = null
    private var billingClient: BillingClient? = null
    private var cachedProductDetails: ProductDetails? = null
    private var isConnecting = false

    private val purchasesUpdatedListener = PurchasesUpdatedListener { billingResult, purchases ->
        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            for (purchase in purchases) {
                handlePurchase(purchase)
            }
        }
    }

    fun init(context: Context) {
        val appContext = context.applicationContext
        if (prefs == null) {
            val sp = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            _isPro.value = sp.getBoolean(KEY_PRO_UNLOCKED, false)
        }

        if (billingClient == null) {
            try {
                billingClient = BillingClient.newBuilder(appContext)
                    .setListener(purchasesUpdatedListener)
                    .enablePendingPurchases(
                        PendingPurchasesParams.newBuilder()
                            .enableOneTimeProducts()
                            .build()
                    )
                    .build()
                connectAndQuery()
            } catch (_: Throwable) {
            }
        }
    }

    private fun connectAndQuery(onReady: (() -> Unit)? = null) {
        val client = billingClient ?: return
        if (client.isReady) {
            queryProductDetails()
            queryAndSyncPurchases()
            onReady?.invoke()
            return
        }
        if (isConnecting) return
        isConnecting = true

        try {
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    isConnecting = false
                    if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        queryProductDetails()
                        queryAndSyncPurchases()
                        onReady?.invoke()
                    }
                }

                override fun onBillingServiceDisconnected() {
                    isConnecting = false
                }
            })
        } catch (_: Throwable) {
            isConnecting = false
        }
    }

    private fun queryProductDetails() {
        val client = billingClient ?: return
        if (!client.isReady) return

        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRO_PRODUCT_ID)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        client.queryProductDetailsAsync(params) { billingResult, queryResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val details = queryResult.productDetailsList.firstOrNull()
                cachedProductDetails = details
                _formattedPrice.value = details?.oneTimePurchaseOfferDetails?.formattedPrice
            }
        }
    }

    fun queryAndSyncPurchases(onDone: ((Boolean) -> Unit)? = null) {
        val client = billingClient
        if (client == null || !client.isReady) {
            onDone?.invoke(_isPro.value)
            return
        }

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        client.queryPurchasesAsync(params) { billingResult, purchasesList ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                var foundPro = false
                for (purchase in purchasesList) {
                    if (purchase.products.contains(PRO_PRODUCT_ID) &&
                        purchase.purchaseState == Purchase.PurchaseState.PURCHASED
                    ) {
                        handlePurchase(purchase)
                        foundPro = true
                    }
                }
                onDone?.invoke(foundPro)
            } else {
                onDone?.invoke(_isPro.value)
            }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (purchase.products.contains(PRO_PRODUCT_ID) &&
            purchase.purchaseState == Purchase.PurchaseState.PURCHASED
        ) {
            setProUnlocked(true)
            if (!purchase.isAcknowledged) {
                val ackParams = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(purchase.purchaseToken)
                    .build()
                billingClient?.acknowledgePurchase(ackParams) { }
            }
        }
    }

    fun launchPurchase(activity: Activity): String? {
        val client = billingClient
        val details = cachedProductDetails
        if (client == null || !client.isReady || details == null) {
            connectAndQuery()
            return "Producto aún no disponible en Play Store. Subí primero el .aab y creá '$PRO_PRODUCT_ID'."
        }

        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .build()

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .build()

        val result = client.launchBillingFlow(activity, flowParams)
        return if (result.responseCode == BillingClient.BillingResponseCode.OK) {
            null
        } else {
            "No se pudo iniciar la compra (${result.debugMessage})"
        }
    }

    fun restorePurchases(onResult: (Boolean) -> Unit) {
        val client = billingClient
        if (client == null || !client.isReady) {
            connectAndQuery {
                queryAndSyncPurchases(onResult)
            }
        } else {
            queryAndSyncPurchases(onResult)
        }
    }

    fun setProUnlocked(unlocked: Boolean) {
        _isPro.value = unlocked
        prefs?.edit()?.putBoolean(KEY_PRO_UNLOCKED, unlocked)?.apply()
    }

    fun isFeatureUnlocked(isProFeature: Boolean): Boolean {
        return !isProFeature || _isPro.value
    }
}
