package com.example.sikrepmus.ui.components

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.sikrepmus.BuildConfig
import com.example.sikrepmus.billing.ProFeature
import com.example.sikrepmus.billing.ProManager
import com.example.sikrepmus.ui.theme.HairlineBorder
import com.example.sikrepmus.ui.theme.MonoTabularStyle
import com.example.sikrepmus.ui.theme.SurfaceLevel1
import com.example.sikrepmus.ui.theme.SurfaceLevel2

@Composable
fun ProUpgradeDialog(
    isPro: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val formattedPrice by ProManager.formattedPrice.collectAsState()
    val primary = MaterialTheme.colorScheme.primary

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(26.dp),
            color = SurfaceLevel1,
            border = BorderStroke(1.dp, primary.copy(alpha = 0.45f)),
            shadowElevation = 20.dp
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = primary.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, primary.copy(alpha = 0.4f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "PAGO ÚNICO · SIN SUSCRIPCIONES",
                                style = MonoTabularStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = primary
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Cerrar",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (isPro) "SikRep Pro Activo" else "Desbloqueá SikRep Pro",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Llevá tu música al nivel audiófilo para siempre.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProFeature.entries.forEach { feature ->
                        Surface(
                            color = SurfaceLevel2,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = feature.title,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = feature.subtitle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                if (!isPro) {
                    Button(
                        onClick = {
                            if (activity != null) {
                                val error = ProManager.launchPurchase(activity)
                                if (error != null) {
                                    Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        val priceSuffix = formattedPrice?.let { " · $it" } ?: ""
                        Text(
                            text = "Desbloquear para siempre$priceSuffix",
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    TextButton(
                        onClick = {
                            ProManager.restorePurchases { restored ->
                                val msg = if (restored) "¡Compra Pro restaurada!" else "No se encontraron compras previas"
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                if (restored) onDismiss()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Restaurar compra", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (BuildConfig.DEBUG) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            val next = !isPro
                            ProManager.setProUnlocked(next)
                            val msg = if (next) "Debug: Modo Pro activado" else "Debug: Simulando versión Gratis"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineBorder)
                    ) {
                        Text(
                            text = if (isPro) "Debug: Simular versión Gratis" else "Debug: Activar Pro sin pagar",
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}
