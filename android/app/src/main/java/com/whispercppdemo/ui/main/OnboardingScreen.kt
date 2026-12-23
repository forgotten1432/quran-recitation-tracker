package com.whispercppdemo.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whispercppdemo.ui.theme.AmiriFontFamily
import com.whispercppdemo.ui.theme.LocalQuranPalette

private data class OnboardingPage(
    val icon: ImageVector,
    val badge: String,
    val title: String,
    val description: String,
    val arabicAccent: String? = null,
)

private val onboardingPages = listOf(
    OnboardingPage(
        icon = Icons.Default.Lock,
        badge = "%100 ÇEVRİMDIŞI & ÖZEL",
        title = "Sesin Yalnızca Cihazında Kalır",
        description = "Yapay zekâ Kur’an tanıma motoru doğrudan telefonunda çalışır. İnternet gerekmez; sesin hiçbir sunucuya gönderilmez veya kaydedilmez.",
        arabicAccent = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
    ),
    OnboardingPage(
        icon = Icons.Default.AutoAwesome,
        badge = "AKILLI EZBER STÜDYOSU",
        title = "Okudukça Açılan Mushaf",
        description = "Ezber modunda kelimeler gizli başlar, sen okudukça canlı açılır. Takıldığında tek tıkla ipucu al, oturum sonunda hatalı ayetleri tekrar et.",
    ),
    OnboardingPage(
        icon = Icons.Default.Mic,
        badge = "SON ADIM",
        title = "Mikrofon İzni",
        description = "Tilavetini canlı takip edebilmek için mikrofon iznine ihtiyacımız var. İzni istediğin zaman telefon ayarlarından değiştirebilirsin.",
    ),
)

@Composable
fun OnboardingScreen(
    onRequestMicAndFinish: () -> Unit,
    onFinishWithoutMic: () -> Unit,
) {
    val p = LocalQuranPalette.current
    var pageIndex by remember { mutableIntStateOf(0) }
    val page = onboardingPages[pageIndex]
    val isLast = pageIndex == onboardingPages.lastIndex

    Surface(
        color = p.bg,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                if (!isLast) {
                    TextButton(onClick = onFinishWithoutMic) {
                        Text("Atla", color = p.muted)
                    }
                } else {
                    Spacer(Modifier.height(48.dp))
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(p.emeraldContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = page.icon,
                        contentDescription = null,
                        tint = p.emerald,
                        modifier = Modifier.size(42.dp),
                    )
                }

                StudioBadge(page.badge, p.goldContainer, p.gold)

                Text(
                    text = page.title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.ink,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = page.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = p.muted,
                    textAlign = TextAlign.Center,
                )

                page.arabicAccent?.let { arabic ->
                    Surface(
                        color = p.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, p.border),
                    ) {
                        Text(
                            text = arabic,
                            fontFamily = AmiriFontFamily,
                            fontSize = 24.sp,
                            color = p.gold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    onboardingPages.indices.forEach { idx ->
                        val active = idx == pageIndex
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(if (active) 24.dp else 8.dp)
                                .clip(CircleShape)
                                .background(if (active) p.emerald else p.border),
                        )
                    }
                }

                if (isLast) {
                    Button(
                        onClick = onRequestMicAndFinish,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = p.emerald,
                            contentColor = if (p.isDark) Color(0xFF072219) else Color.White,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Mikrofon İzni Ver ve Başla", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                    TextButton(onClick = onFinishWithoutMic) {
                        Text("Şimdilik İzin Vermeden Devam Et", color = p.muted, fontSize = 13.sp)
                    }
                } else {
                    Button(
                        onClick = { pageIndex++ },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = p.emerald,
                            contentColor = if (p.isDark) Color(0xFF072219) else Color.White,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) {
                        Text("Devam Et", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.ArrowForward, contentDescription = null)
                    }
                }
            }
        }
    }
}
