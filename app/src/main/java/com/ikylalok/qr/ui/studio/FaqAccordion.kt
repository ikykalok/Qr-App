package com.ikylalok.qr.ui.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ikylalok.qr.ui.theme.GeneralSansFontFamily
import com.ikylalok.qr.ui.theme.QrColors

private data class FaqItem(
    val question: String,
    val answer: String,
)

private val FAQ_ITEMS = listOf(
    FaqItem(
        question = "Is it really free?",
        answer = "Yes. No account, no watermark, no subscription and no trial limit. Create as many QR codes as you like in Studio and save clean high-resolution PNG files.",
    ),
    FaqItem(
        question = "Does the QR code expire?",
        answer = "No. Your link or text is encoded directly into the QR code without passing through any server or redirect, so it keeps working permanently and never tracks scans.",
    ),
    FaqItem(
        question = "Can I use my own image or edit an existing design?",
        answer = "Both. Pick any image from your phone into Studio, or open any QR code from the gallery and tap Edit this to load and customize its artwork directly with your own link, framing, and filters.",
    ),
    FaqItem(
        question = "Can I change the link after printing?",
        answer = "No—because there is no middleman server, the destination is baked straight into the QR code pattern. Double-check your link and test scanning before printing.",
    ),
    FaqItem(
        question = "Will my QR code actually scan?",
        answer = "Studio runs a live readability check after every adjustment and warns you if dots become hard to decode. Still, always test the exported PNG on two different phone cameras before printing.",
    ),
    FaqItem(
        question = "Which images work best?",
        answer = "Images with a clear central subject, balanced contrast, and clean edges work best. Use the Subject area controls to keep key details light while raising Scan protection on the background.",
    ),
    FaqItem(
        question = "Are my images uploaded anywhere?",
        answer = "No. Every QR code is generated and rendered 100% locally on your device using native code. Your images and links never leave your phone.",
    ),
    FaqItem(
        question = "Can I use exported QR codes commercially?",
        answer = "Yes. Any QR code you export from Studio is yours to use for personal or commercial projects—just make sure you have the rights to any custom image you supply.",
    ),
)

@Composable
fun FaqAccordion(modifier: Modifier = Modifier) {
    var openIndex by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(QrColors.Panel)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        FAQ_ITEMS.forEachIndexed { idx, item ->
            val isOpen = openIndex == idx
            val plusRotation by animateFloatAsState(
                targetValue = if (isOpen) 180f else 0f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "faqIcon",
            )
            val verticalArmRotation by animateFloatAsState(
                targetValue = if (isOpen) 0f else 90f,
                animationSpec = tween(300),
                label = "faqArm",
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { openIndex = if (isOpen) null else idx },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = item.question,
                        fontFamily = GeneralSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        color = QrColors.Ink,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 16.dp),
                    )
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .rotate(plusRotation),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(12.dp)
                                .height(1.5.dp)
                                .background(if (isOpen) QrColors.Ink else QrColors.Muted),
                        )
                        Box(
                            modifier = Modifier
                                .width(12.dp)
                                .height(1.5.dp)
                                .rotate(verticalArmRotation)
                                .background(if (isOpen) QrColors.Ink else QrColors.Muted),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = isOpen,
                    enter = fadeIn(tween(240)) + expandVertically(tween(320)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(260)),
                ) {
                    Text(
                        text = item.answer,
                        fontFamily = GeneralSansFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = QrColors.Muted,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }
            }

            if (idx < FAQ_ITEMS.lastIndex) {
                HorizontalDivider(color = QrColors.Line, thickness = 1.dp)
            }
        }
    }
}
