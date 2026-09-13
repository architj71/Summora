package com.summora.app.ui.legal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val LegalBackgroundColor = Color(0xFF000000)
val LegalPrimaryText = Color(0xFFFFFFFF)
val LegalSecondaryText = Color(0xFFA9A9A9)

enum class LegalType {
    PRIVACY_POLICY,
    TERMS_OF_SERVICE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalScreen(
    type: LegalType,
    onNavigateBack: () -> Unit
) {
    val title = when (type) {
        LegalType.PRIVACY_POLICY -> "Privacy Policy"
        LegalType.TERMS_OF_SERVICE -> "Terms of Service"
    }

    val content = when (type) {
        LegalType.PRIVACY_POLICY -> getPrivacyPolicyText()
        LegalType.TERMS_OF_SERVICE -> getTermsOfServiceText()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        containerColor = LegalBackgroundColor,
        topBar = {
            CenterAlignedTopAppBar(
                windowInsets = WindowInsets(0.dp),
                title = { 
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = LegalPrimaryText
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = LegalPrimaryText
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = LegalBackgroundColor,
                    scrolledContainerColor = LegalBackgroundColor
                )
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 120.dp)
        ) {
            item {
                Text(
                    text = "Last Updated: July 20, 2026",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = LegalSecondaryText,
                    modifier = Modifier.padding(bottom = 32.dp)
                )
            }
            
            content.forEach { section ->
                item {
                    Text(
                        text = section.title,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = LegalPrimaryText,
                        modifier = Modifier.padding(bottom = 12.dp, top = 24.dp)
                    )
                }
                item {
                    Text(
                        text = section.body,
                        fontSize = 16.sp,
                        lineHeight = 26.sp, // Taller line height for readability
                        color = LegalSecondaryText,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
            }
        }
    }
}

data class LegalSection(val title: String, val body: String)

private fun getPrivacyPolicyText(): List<LegalSection> {
    return listOf(
        LegalSection(
            "Last Updated: August 2026",
            "Welcome to Summora. This Privacy Policy explains how we collect, use, disclose, and protect your information when you use the Summora mobile application (the “Service”). By accessing or using the Service, you agree to the practices described in this Privacy Policy."
        ),
        LegalSection(
            "1. Information We Collect",
            "We may collect information you provide when creating an account, including your name, email address, profile photo, and a unique account identifier. We may also collect information related to your use of the Service, including saved podcasts, followed creators, reading history, preferences, and onboarding status. Limited technical information may be collected automatically to operate, secure, and improve the Service."
        ),
        LegalSection(
            "2. How We Use Your Information",
            "We use your information to authenticate your account, personalize your experience, synchronize your data across devices, provide AI-powered features, maintain security, improve performance, respond to support requests, and comply with applicable legal obligations. We do not sell your personal information."
        ),
        LegalSection(
            "3. AI-Generated Content",
            "Certain features use artificial intelligence to generate podcast summaries and answer questions based on podcast content. AI-generated content is provided for informational purposes and may occasionally contain inaccuracies or omissions. Users should refer to the original podcast for complete context."
        ),
        LegalSection(
            "4. Third-Party Content",
            "The Service may display podcast metadata, creator information, thumbnails, and other publicly available content obtained from third-party platforms. All rights remain with their respective owners. Summora does not claim ownership of third-party intellectual property. AI-generated summaries are original machine-generated interpretations intended to enhance discovery and understanding. Where available, links to the original source are provided. If a creator or rights holder requests correction or removal of content associated with their work, such requests will be reviewed and handled where appropriate."
        ),
        LegalSection(
            "5. Information Sharing",
            "We may share information with trusted service providers that help operate the Service or where required by law. We do not sell or rent your personal information."
        ),
        LegalSection(
            "6. Data Security",
            "Reasonable administrative and technical safeguards are used to protect your information. However, no method of electronic storage or transmission over the Internet is completely secure."
        ),
        LegalSection(
            "7. Data Retention",
            "Information is retained only as long as necessary to provide the Service, comply with legal obligations, resolve disputes, and enforce our policies. You may request deletion of your account."
        ),
        LegalSection(
            "8. Your Rights",
            "You may access, update, or delete your account where supported. Upon deletion, personal information associated with your account will be removed or anonymized within a reasonable period, subject to legal or technical requirements."
        ),
        LegalSection(
            "9. Children's Privacy",
            "The Service is intended for users aged 13 years and older. We do not knowingly collect personal information from children under 13."
        ),
        LegalSection(
            "10. Changes to This Policy",
            "We may update this Privacy Policy from time to time. The latest version will always be made available through the Service."
        ),
        LegalSection(
            "11. Contact",
            "For questions regarding this Privacy Policy, privacy requests, or creator content concerns, please contact the developer using the contact information provided in the application or its official listing."
        )
    )
}

private fun getTermsOfServiceText(): List<LegalSection> {
    return listOf(
        LegalSection(
            "Last Updated: August 2026",
            "These Terms & Conditions govern your use of the Summora mobile application (the “Service”). By accessing or using the Service, you agree to be bound by these Terms. If you do not agree, please discontinue use of the Service."
        ),
        LegalSection(
            "1. Eligibility",
            "You must be at least 13 years of age to use the Service. By using the Service, you confirm that you meet this requirement."
        ),
        LegalSection(
            "2. Accounts",
            "You are responsible for maintaining the security of your account and for all activities conducted through it."
        ),
        LegalSection(
            "3. Acceptable Use",
            "You agree not to misuse the Service, attempt unauthorized access, interfere with its operation, automate abusive requests, reverse engineer the application where prohibited by law, or use the Service for unlawful purposes."
        ),
        LegalSection(
            "4. AI Features",
            "Summora provides AI-generated summaries and conversational responses for informational purposes only. These outputs may contain inaccuracies and should not be considered professional advice."
        ),
        LegalSection(
            "5. Third-Party Content",
            "The Service may display podcast metadata, creator information, thumbnails, and other publicly available content from third-party platforms. Ownership of such content remains with the respective rights holders. Summora does not claim ownership of third-party content and encourages users to access the original podcast through the provided source link."
        ),
        LegalSection(
            "6. Intellectual Property",
            "All rights in the Summora application, including its design, branding, software, and original content, remain the property of the developer unless otherwise stated."
        ),
        LegalSection(
            "7. Availability",
            "We may modify, suspend, or discontinue any feature of the Service at any time without prior notice."
        ),
        LegalSection(
            "8. Account Termination",
            "We reserve the right to suspend or terminate access where these Terms are violated or the Service is abused."
        ),
        LegalSection(
            "9. Limitation of Liability",
            "The Service is provided on an 'as is' and 'as available' basis without warranties of any kind. To the fullest extent permitted by law, we are not liable for indirect, incidental, or consequential damages arising from the use of the Service."
        ),
        LegalSection(
            "10. Changes to the Terms",
            "These Terms may be updated from time to time. Continued use of the Service after changes become effective constitutes acceptance of the revised Terms."
        ),
        LegalSection(
            "11. Governing Law",
            "These Terms are governed by the laws of India, without regard to conflict of law principles."
        ),
        LegalSection(
            "12. Contact",
            "Questions regarding these Terms may be directed to the developer using the contact information provided within the application or its official listing."
        )
    )
}
