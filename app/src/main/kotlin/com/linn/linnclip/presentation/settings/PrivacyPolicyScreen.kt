package com.linn.linnclip.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.AppText

/**
 * Privacy Policy — shown in the selected language only (Myanmar or
 * English), describing what LinnClip actually collects and why.
 */
@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    AppScaffold(
        title = AppStrings.t("ကိုယ်ရေးအချက်အလက် မူဝါဒ", "Privacy Policy"),
        onBack = onBack,
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                text = AppStrings.t(
                    "နောက်ဆုံး ပြင်ဆင်သည့်ရက်: 2026-12-23",
                    "Last updated: 2026-12-23",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
            )
            PolicySection(
                titleMy = "၁။ စုဆောင်းသော အချက်အလက်များ",
                titleEn = "1. Information we collect",
                bodyMy = "• Telegram အကောင့် အချက်အလက်: အမည်၊ @username နှင့် Telegram ID (login ဝင်ရန်နှင့် အကောင့် ခွဲခြားရန်)။ App ထဲတွင် Telegram ID အစား LinnClip ID ကိုသာ ပြပါသည်။\n" +
                    "• သင်တင်လိုက်သော video ဖိုင်များ၊ YouTube/TikTok link များနှင့် ရွေးချယ်ထားသော tool ဆက်တင်များ။\n" +
                    "• ထုတ်လုပ်ပြီးသော ရလဒ်များ: စာတန်းထိုးများ၊ transcript များ၊ အသံနှင့် video ရလဒ်များ (Library ထဲတွင် သိမ်းထားပါသည်)။\n" +
                    "• ငွေပေးချေမှု screenshot များ၊ Plan နှင့် credit မှတ်တမ်းများ။",
                bodyEn = "• Telegram account information: your name, @username and Telegram ID (to log you in and identify your account). The app shows a LinnClip ID instead of your Telegram ID.\n" +
                    "• Videos you upload, YouTube/TikTok links you submit, and the tool settings you choose.\n" +
                    "• Results we generate for you: subtitles, transcripts, voiceovers and videos (kept in your Library).\n" +
                    "• Payment screenshots, and your plan and credit records.",
            )
            PolicySection(
                titleMy = "၂။ အသုံးပြုသည့် ရည်ရွယ်ချက်",
                titleEn = "2. Why we use it",
                bodyMy = "အချက်အလက်များကို login ဝင်ရန်၊ သင်တောင်းဆိုသော Recap / Subtitles / Voiceover / Translate လုပ်ငန်းများ လုပ်ဆောင်ရန်၊ ငွေပေးချေမှု အတည်ပြုရန်၊ Plan နှင့် credit စီမံရန်နှင့် အကူအညီ တောင်းခံမှုများ ဖြေကြားရန်သာ အသုံးပြုပါသည်။ သင့်အချက်အလက်များကို မရောင်းချပါ။",
                bodyEn = "We use this information only to log you in, run the Recap / Subtitles / Voiceover / Translate jobs you request, approve payments, manage your plan and credits, and answer support requests. We do not sell your data.",
            )
            PolicySection(
                titleMy = "၃။ လုပ်ဆောင်မှုနှင့် ပြင်ပ ဝန်ဆောင်မှုများ",
                titleEn = "3. Processing and third parties",
                bodyMy = "လုပ်ငန်းများကို LinnClip server ပေါ်တွင် လုပ်ဆောင်ပါသည်။ လုပ်ငန်းအလိုက် အောက်ပါ ပြင်ပ ဝန်ဆောင်မှုများကို သုံးနိုင်ပါသည်:\n" +
                    "• Telegram — login code ပို့ရန်နှင့် အကြောင်းကြားစာများအတွက်။\n" +
                    "• Google Gemini — စာသားထုတ်ယူခြင်းနှင့် ဘာသာပြန်ခြင်းအတွက် (video မှ အသံ/စာသားကို ပို့နိုင်ပါသည်)။\n" +
                    "• Microsoft Edge TTS — AI အသံ ထုတ်လုပ်ရန်အတွက် (ဖတ်ရမည့် စာသားကို ပို့ပါသည်)။\n" +
                    "ဤဝန်ဆောင်မှုများသို့ လုပ်ငန်းပြီးမြောက်ရန် လိုအပ်သော အချက်အလက်သာ ပို့ပါသည်။",
                bodyEn = "Jobs run on the LinnClip server. Depending on the job, these third-party services may be used:\n" +
                    "• Telegram — to send your login code and notifications.\n" +
                    "• Google Gemini — for transcription and translation (audio/text from your video may be sent).\n" +
                    "• Microsoft Edge TTS — to generate AI voices (the text to be read is sent).\n" +
                    "Only the information needed to complete your job is sent to these services.",
            )
            PolicySection(
                titleMy = "၄။ သိမ်းဆည်းမှုနှင့် ထိန်းသိမ်းကာလ",
                titleEn = "4. Storage and retention",
                bodyMy = "အကောင့်၊ Plan/credit မှတ်တမ်းနှင့် ရလဒ်များကို LinnClip server ပေါ်တွင် သိမ်းထားပြီး၊ အချို့ရလဒ်များကို သင့်ဖုန်းထဲရှိ Library တွင်လည်း သိမ်းထားပါသည်။ Library မှ သင်ဖျက်လိုက်သော အရာများ ဖုန်းထဲမှ ပျက်သွားပါမည်။ Server ပေါ်ရှိ အချက်အလက်များကို သင်က Admin ထံ ဖျက်ရန် တောင်းဆိုသည်အထိ ထိန်းသိမ်းထားပါသည်။",
                bodyEn = "Your account, plan/credit records and results are stored on the LinnClip server, and some results are also kept in the Library on your phone. Items you delete from the Library are removed from your phone. Information on the server is kept until you ask the admin to delete it.",
            )
            PolicySection(
                titleMy = "၅။ ငွေပေးချေမှု",
                titleEn = "5. Payments",
                bodyMy = "ငွေပေးချေမှု screenshot များကို ငွေလွှဲမှု စစ်ဆေးအတည်ပြုရန်သာ အသုံးပြုပြီး၊ အခြားရည်ရွယ်ချက်အတွက် မသုံးပါ၊ မမျှဝေပါ။ KBZ Pay / Wave Pay နံပါတ်များမှာ ငွေလွှဲလက်ခံရန် ပြထားသော နံပါတ်များသာ ဖြစ်ပါသည်။",
                bodyEn = "Payment screenshots are used only to verify and approve your payment. They are not used for anything else and are not shared. The KBZ Pay / Wave Pay numbers shown are simply the numbers to send payment to.",
            )
            PolicySection(
                titleMy = "၆။ သင့်အခွင့်အရေးများ",
                titleEn = "6. Your rights",
                bodyMy = "သင့်အကောင့်နှင့် အချက်အလက်များ ဖျက်ရန်၊ သို့မဟုတ် သင့်အချက်အလက်များအကြောင်း မေးမြန်းရန် Admin ထံ အချိန်မရွေး ဆက်သွယ်နိုင်ပါသည်။ ဖျက်ရန် တောင်းဆိုပါက server ပေါ်ရှိ သင့်အကောင့်နှင့် ဆက်စပ်အချက်အလက်များကို ဖျက်ပေးပါမည်။",
                bodyEn = "You may contact the admin at any time to ask about your information, or to have your account and data deleted. On request, your account and related information on the server will be deleted.",
            )
            PolicySection(
                titleMy = "၇။ ဆက်သွယ်ရန်",
                titleEn = "7. Contact",
                bodyMy = "ကိုယ်ရေးအချက်အလက်ဆိုင်ရာ မေးမြန်းမှုများအတွက် @Linncliploginbot မှတစ်ဆင့် သို့မဟုတ် Admin ထံ တိုက်ရိုက် ဆက်သွယ်ပါ။",
                bodyEn = "For privacy questions, contact us through @Linncliploginbot or message the admin directly.",
            )
            PolicySection(
                titleMy = "၈။ မူဝါဒ ပြောင်းလဲမှုများ",
                titleEn = "8. Changes to this policy",
                bodyMy = "ဤမူဝါဒကို ပြင်ဆင်ပါက အထက်ပါ \"နောက်ဆုံး ပြင်ဆင်သည့်ရက်\" ကို ပြောင်းလဲပေးပါမည်။",
                bodyEn = "If this policy changes, the \"Last updated\" date above will change.",
            )
        }
    }
}

@Composable
private fun PolicySection(
    titleMy: String,
    titleEn: String,
    bodyMy: String,
    bodyEn: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = AppStrings.t(titleMy, titleEn),
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = AppText,
        )
        Text(
            text = AppStrings.t(bodyMy, bodyEn),
            style = MaterialTheme.typography.bodyMedium,
            color = MutedText,
        )
    }
}
