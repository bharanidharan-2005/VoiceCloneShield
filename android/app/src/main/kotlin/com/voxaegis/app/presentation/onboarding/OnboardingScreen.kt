package com.voxaegis.app.presentation.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.voxaegis.app.presentation.components.SecurityCard
import com.voxaegis.app.presentation.components.VoxAegisLogo
import com.voxaegis.app.presentation.theme.CharcoalSurface
import com.voxaegis.app.presentation.theme.ElectricBlue
import com.voxaegis.app.presentation.theme.NavyBackground
import com.voxaegis.app.presentation.theme.PrimaryBlue
import com.voxaegis.app.presentation.theme.SubtleBorder
import com.voxaegis.app.presentation.theme.TextPrimary
import com.voxaegis.app.presentation.theme.TextSecondary
import com.voxaegis.app.presentation.theme.VoxAegisSpacing
import kotlinx.coroutines.launch

private data class OnboardingPage(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val permissionNote: String
)

private val ONBOARDING_PAGES = listOf(
    OnboardingPage(
        icon = Icons.Rounded.GraphicEq,
        title = "AI Voice Cloning Detection",
        description = "Inspect voice notes and saved recordings for synthetic speech patterns and cloned impersonation artifacts.",
        permissionNote = "Uses only the audio file you explicitly pick via Android's document selector."
    ),
    OnboardingPage(
        icon = Icons.Rounded.RecordVoiceOver,
        title = "Scam Conversation Analysis",
        description = "Identify urgent coercion, OTP/UPI requests, and impersonation tactics alongside acoustic authenticity signals.",
        permissionNote = "On-device analysis architecture is being built cleanly for local-first processing."
    ),
    OnboardingPage(
        icon = Icons.Rounded.PhoneInTalk,
        title = "Caller & Family Protection",
        description = "Prepare trusted contacts, safe-word verification, and call screening workflows built for families and senior citizens.",
        permissionNote = "Permissions (Microphone, Notifications, Contacts, Call Screening) are only requested when you activate a feature."
    ),
    OnboardingPage(
        icon = Icons.Rounded.Lock,
        title = "Privacy-First Architecture",
        description = "No hidden microphone recording, no address book harvesting, and Keystore-backed local protection for your preferences.",
        permissionNote = "You stay in control of all permissions and local storage at every step."
    )
)

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_PAGES.size })
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = NavyBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(VoxAegisSpacing.xl),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VoxAegisLogo(size = 34.dp)
                    Text(
                        text = "VoxAegis",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                }
                TextButton(onClick = { viewModel.completeOnboarding(onFinished) }) {
                    Text("Skip", color = ElectricBlue)
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f)
            ) { index ->
                val page = ONBOARDING_PAGES[index]
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = VoxAegisSpacing.lg),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = CharcoalSurface,
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, ElectricBlue.copy(alpha = 0.45f))
                    ) {
                        Icon(
                            imageVector = page.icon,
                            contentDescription = null,
                            tint = ElectricBlue,
                            modifier = Modifier.padding(24.dp).size(44.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = page.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    SecurityCard(highlighted = true) {
                        Text(
                            text = "Permission & Privacy Note",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlue
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = page.permissionNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(ONBOARDING_PAGES.size) { index ->
                        val active = pagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(if (active) 10.dp else 7.dp)
                                .background(
                                    color = if (active) PrimaryBlue else SubtleBorder,
                                    shape = CircleShape
                                )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (pagerState.currentPage > 0) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Back")
                        }
                    }
                    Button(
                        onClick = {
                            if (pagerState.currentPage < ONBOARDING_PAGES.lastIndex) {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            } else {
                                viewModel.completeOnboarding(onFinished)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            if (pagerState.currentPage == ONBOARDING_PAGES.lastIndex) {
                                "Get Started"
                            } else {
                                "Next"
                            }
                        )
                    }
                }
            }
        }
    }
}
