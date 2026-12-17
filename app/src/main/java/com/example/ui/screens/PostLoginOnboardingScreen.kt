package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Paragliding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmberGold
import kotlinx.coroutines.delay
import kotlin.math.abs

private val RandomNicknamePool = listOf(
    "BooyahAce7",
    "Vanguard99",
    "BermudaFox",
    "BlazeStriker",
    "NovaSniper",
    "ApexKelly7",
    "StormKing88",
    "PhantomX9"
)

@Composable
fun PostLoginOnboardingScreen(
    currentUserId: String,
    initialNickname: String,
    onCompleteOnboarding: (nickname: String, experienceTier: String) -> Unit,
    modifier: Modifier = Modifier
) {
    // 0 = Welcome Intro Dialogue, 1 = Nickname Input, 2 = ID Card Reveal, 3 = Experience Selection
    var step by rememberSaveable { mutableIntStateOf(0) }
    var nickname by rememberSaveable {
        mutableStateOf(
            initialNickname.trim().take(12).let { if (it.length >= 2) it else "" }
        )
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val numericUid = remember(currentUserId) {
        val raw = abs(currentUserId.hashCode().toLong())
        "19${(raw % 89999999L + 10000000L)}"
    }

    LaunchedEffect(step) {
        when (step) {
            0 -> {
                delay(1600L)
                step = 1
            }
            2 -> {
                delay(2000L)
                step = 3
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A1220))
            .testTag("post_login_onboarding")
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_onboarding_helipad),
            contentDescription = "Free Fire Advance Helipad Onboarding",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            alignment = Alignment.CenterStart
        )

        // Subtle scrim during Step 3 so selection cards stand out crisply
        if (step == 3) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val isWide = maxWidth >= 560.dp

            when (step) {
                0 -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { step = 1 }
                    ) {
                        GuideDialogueBar(
                            speaker = "Kelly",
                            line = "Welcome to the fun and thrilling battlefield!",
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    }
                }

                1 -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Right-aligned on wide landscape, center-bottom above dialogue on portrait
                        Column(
                            modifier = Modifier
                                .align(if (isWide) Alignment.CenterEnd else Alignment.BottomCenter)
                                .padding(
                                    end = if (isWide) 32.dp else 16.dp,
                                    start = 16.dp,
                                    bottom = if (isWide) 54.dp else 86.dp
                                )
                                .widthIn(max = 360.dp)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                color = Color(0xFF151926).copy(alpha = 0.92f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.8.dp,
                                    Brush.horizontalGradient(listOf(EmberGold, Color(0xFF8E54E9), EmberGold))
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "FREE FIRE ADVANCE",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 1.sp
                                        )
                                        Text(
                                            text = "CALLSIGN",
                                            color = EmberGold,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // Dark Nickname Input Bar with 0/12 counter & Dice button
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFF0A0D14))
                                            .border(
                                                1.dp,
                                                EmberGold.copy(alpha = 0.6f),
                                                RoundedCornerShape(6.dp)
                                            )
                                            .padding(start = 12.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier.weight(1f),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (nickname.isEmpty()) {
                                                Text(
                                                    text = "Nickname",
                                                    color = Color.White.copy(alpha = 0.45f),
                                                    fontSize = 14.sp
                                                )
                                            }
                                            BasicTextField(
                                                value = nickname,
                                                onValueChange = { updated ->
                                                    if (updated.length <= 12) {
                                                        nickname = updated
                                                        validationError = null
                                                    }
                                                },
                                                singleLine = true,
                                                textStyle = TextStyle(
                                                    color = Color.White,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                cursorBrush = SolidColor(EmberGold),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("onboarding_nickname_input")
                                            )
                                        }

                                        Text(
                                            text = "${nickname.length}/12",
                                            color = Color.White.copy(alpha = 0.7f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        IconButton(
                                            onClick = {
                                                val next = RandomNicknamePool.filter { it != nickname }.random()
                                                nickname = next
                                                validationError = null
                                            },
                                            modifier = Modifier
                                                .size(44.dp)
                                                .testTag("onboarding_random_nickname_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Casino,
                                                contentDescription = "Generate random nickname",
                                                tint = EmberGold,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    if (validationError != null) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = validationError!!,
                                            color = CrimsonDanger,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "You can change it for free once later",
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Button(
                                onClick = {
                                    val clean = nickname.trim()
                                    if (clean.length < 2) {
                                        validationError = "Enter at least 2 characters or tap the dice"
                                    } else {
                                        nickname = clean
                                        step = 2
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFFFD447),
                                    contentColor = Color(0xFF1A1405)
                                ),
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = PaddingValues(horizontal = 28.dp),
                                modifier = Modifier
                                    .widthIn(min = 188.dp)
                                    .height(48.dp)
                                    .testTag("onboarding_lets_go_button")
                            ) {
                                Text(
                                    text = "LET'S GO!",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 15.sp,
                                    letterSpacing = 0.8.sp
                                )
                            }
                        }

                        GuideDialogueBar(
                            speaker = "Kelly",
                            line = "First, tell me what nickname you would like to use.",
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    }
                }

                2 -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { step = 3 }
                    ) {
                        // Centered ID Card Reveal matching 00:24
                        Surface(
                            color = Color(0xFF151824).copy(alpha = 0.94f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                2.dp,
                                Brush.horizontalGradient(listOf(EmberGold, Color(0xFF8E54E9), EmberGold))
                            ),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                                .widthIn(max = 360.dp)
                                .fillMaxWidth()
                                .testTag("onboarding_id_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "FREE FIRE ADVANCE",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 1.sp
                                    )
                                    Text(
                                        text = "SURVIVOR ID",
                                        color = EmberGold,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(18.dp))
                                Text(
                                    text = nickname.trim().ifBlank { "Striker" },
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "UID $numericUid",
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.sp
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }

                        GuideDialogueBar(
                            speaker = "Kelly",
                            line = "This is your ID card. Keep it safe.",
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // Top Kelly Avatar + Prompt Bubble matching 00:28
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_art),
                                contentDescription = "Kelly Guide",
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, EmberGold, CircleShape),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "Kelly: Pick the option that best meets your needs!",
                                    color = Color(0xFF1A1E28),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(22.dp))

                        val tiers = listOf(
                            Triple("Inexperienced", Icons.Filled.Paragliding, "New to drop zones"),
                            Triple("Experienced", Icons.Filled.GpsFixed, "Ready for tactical combat"),
                            Triple("Veteran", Icons.Filled.MilitaryTech, "Seasoned Booyah contender")
                        )

                        if (isWide) {
                            Row(
                                modifier = Modifier
                                    .widthIn(max = 760.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                tiers.forEach { (title, icon, sub) ->
                                    ExperienceTierCard(
                                        title = title,
                                        subtitle = sub,
                                        icon = icon,
                                        onClick = {
                                            onCompleteOnboarding(nickname.trim().ifBlank { "Striker" }, title)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 360.dp)
                                    .fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                tiers.forEach { (title, icon, sub) ->
                                    ExperienceTierCard(
                                        title = title,
                                        subtitle = sub,
                                        icon = icon,
                                        compactRow = true,
                                        onClick = {
                                            onCompleteOnboarding(nickname.trim().ifBlank { "Striker" }, title)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideDialogueBar(
    speaker: String,
    line: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xFF0A0D16).copy(alpha = 0.84f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.2.dp, EmberGold.copy(alpha = 0.65f)),
        modifier = modifier
            .widthIn(max = 780.dp)
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$speaker: ",
                color = EmberGold,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = line,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ExperienceTierCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compactRow: Boolean = false
) {
    Surface(
        color = Color(0xFF19223B).copy(alpha = 0.94f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            1.8.dp,
            Brush.verticalGradient(listOf(EmberGold, Color(0xFF7B4DFF)))
        ),
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag("experience_tier_${title.lowercase()}")
    ) {
        if (compactRow) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = ElectricCyan,
                    modifier = Modifier.size(36.dp)
                )
                Column {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, ElectricCyan.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = Color.White,
                        modifier = Modifier.size(46.dp)
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
