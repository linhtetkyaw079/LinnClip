package com.linn.linnclip.presentation.plans

import com.linn.linnclip.presentation.common.AppIcon

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linn.linnclip.R
import com.linn.linnclip.domain.model.PaymentNumbers
import com.linn.linnclip.domain.model.PlanOption
import com.linn.linnclip.domain.model.planDisplayName
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.BottomNavBar
import com.linn.linnclip.presentation.common.BottomTab
import com.linn.linnclip.presentation.common.CreditPill
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.DashedPickerBox
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.OutlineButton
import com.linn.linnclip.presentation.common.SectionTitle
import com.linn.linnclip.presentation.common.StatusChip
import com.linn.linnclip.presentation.common.formatExpiryDate
import com.linn.linnclip.presentation.common.formatGrouped
import com.linn.linnclip.presentation.theme.AppGradient
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.BrandViolet
import com.linn.linnclip.presentation.theme.ErrorRed
import com.linn.linnclip.presentation.theme.GlassBrush
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyOutline
import com.linn.linnclip.presentation.theme.SuccessGreen
import com.linn.linnclip.presentation.theme.WarningAmber
import com.linn.linnclip.presentation.theme.AppText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Which sub-view of the Plans route is showing. */
private enum class PlansPage { MAIN, BUY, HISTORY, DONE }

/** A purchasable item: a plan or the credit pack, normalised for the buy flow. */
private data class BuyItem(
    val id: String,
    val name: String,
    val priceMmk: Int,
    val credits: Int,
    val isPack: Boolean,
)

/** A picked payment screenshot, ready to upload. */
private data class PickedScreenshot(
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
)

/**
 * Plans & credits: current plan + balance, the plan cards, credit pack,
 * tool costs, manual KPay/WavePay buy flow with screenshot upload, and
 * payment history. Every number comes from GET /plans + GET /me; a load
 * failure shows an error with Retry instead of hardcoded prices.
 */
@Composable
fun PlansScreen(
    viewModel: PlansViewModel,
    selectedTab: BottomTab,
    startInHistory: Boolean = false,
    onBack: () -> Unit,
    onSelectTab: (BottomTab) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var page by remember {
        mutableStateOf(if (startInHistory) PlansPage.HISTORY else PlansPage.MAIN)
    }
    var buyItem by remember { mutableStateOf<BuyItem?>(null) }

    // Refresh /me + /plans on entry; history loads when first opened.
    LaunchedEffect(Unit) { viewModel.refresh() }
    LaunchedEffect(page) {
        if (page == PlansPage.HISTORY) viewModel.refreshPayments()
    }
    // A submitted screenshot moves the buy flow to its confirmation.
    LaunchedEffect(state.lastReceipt) {
        if (state.lastReceipt != null && page == PlansPage.BUY) {
            page = PlansPage.DONE
        }
    }

    AppScaffold(
        title = when (page) {
            PlansPage.MAIN -> ""
            PlansPage.BUY -> AppStrings.t("ငွေပေးချေမယ်", "Pay")
            PlansPage.HISTORY -> AppStrings.t(
                "ငွေပေးချေမှု မှတ်တမ်း",
                "Payment History",
            )
            PlansPage.DONE -> AppStrings.t("တင်ပြီးပါပြီ", "Submitted")
        },
        onBack = {
            if (page == PlansPage.MAIN) onBack() else page = PlansPage.MAIN
        },
        bottomBar = {
            BottomNavBar(selected = selectedTab, onSelect = onSelectTab)
        },
    ) { _ ->
        when (page) {
            PlansPage.MAIN -> PlansMain(
                state = state,
                onRetry = viewModel::refresh,
                onBuy = { item ->
                    buyItem = item
                    viewModel.clearSubmitError()
                    page = PlansPage.BUY
                },
                onOpenHistory = { page = PlansPage.HISTORY },
            )
            PlansPage.BUY -> {
                val item = buyItem
                if (item == null) {
                    LaunchedEffect(Unit) { page = PlansPage.MAIN }
                } else {
                    BuyContent(
                        state = state,
                        item = item,
                        onSubmit = { shot ->
                            viewModel.submitPayment(
                                itemId = item.id,
                                screenshotUri = shot.uri,
                                fileName = shot.displayName,
                                mimeType = shot.mimeType,
                                fileSizeBytes = shot.sizeBytes,
                            )
                        },
                    )
                }
            }
            PlansPage.HISTORY -> HistoryContent(
                state = state,
                onRetry = viewModel::refreshPayments,
            )
            PlansPage.DONE -> DoneContent(
                state = state,
                onOpenHistory = { page = PlansPage.HISTORY },
                onDone = { page = PlansPage.MAIN },
            )
        }
    }
}

@Composable
private fun PlansMain(
    state: PlansUiState,
    onRetry: () -> Unit,
    onBuy: (BuyItem) -> Unit,
    onOpenHistory: () -> Unit,
) {
    val catalog = state.catalog
    when {
        state.isLoading && catalog == null -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().padding(24.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CircularProgressIndicator(color = BrandLavender)
                    Text(
                        text = AppStrings.t("အစီအစဉ်များ ဖွင့်နေပါတယ်...", "Loading plans..."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                }
            }
        }
        catalog == null -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(32.dp))
                Text(
                    text = AppStrings.t("အစီအစဉ်များ ဖွင့်မရပါ", "Could not load plans"),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = AppText,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = AppStrings.errorText(state.error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ErrorRed,
                    textAlign = TextAlign.Center,
                )
                GradientButton(
                    text = AppStrings.t("ပြန်စမ်းမယ်", "Retry"),
                    onClick = onRetry,
                )
                OutlineButton(
                    text = AppStrings.t("ငွေပေးချေမှု မှတ်တမ်း", "Payment History"),
                    onClick = onOpenHistory,
                )
            }
        }
        else -> {
            val account = state.account
            val paidPlans = catalog.plans.filter { it.priceMmk > 0 }
            val freePlan = catalog.plans.firstOrNull { it.id.lowercase() == "free" }
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = AppStrings.t(
                                    "အစီအစဉ်များနှင့် Credits",
                                    "Plans & Credits",
                                ),
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                color = AppText,
                            )
                            Text(
                                text = AppStrings.t("ကိုယ်နဲ့ ကိုက်တာ ရွေးချယ်ပါ", "Choose what fits you"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedText,
                            )
                        }
                        CreditPill(account = account, onClick = {})
                    }
                }

                if (account != null) {
                    item {
                        CurrentPlanCard(
                            planName = account.planDisplayName,
                            credits = account.credits,
                            expiry = account.planExpiry,
                            isPaid = account.isPaid,
                            freeCredits = freePlan?.credits,
                        )
                    }
                }

                item {
                    SectionTitle(
                        AppStrings.t("အစီအစဉ်များ", "Choose a plan"),
                    )
                }

                items(paidPlans) { plan ->
                    PlanCard(
                        plan = plan,
                        isCurrent = account?.plan?.lowercase() == plan.id.lowercase(),
                        recapCost = catalog.toolCosts?.recap ?: 0,
                        onSubscribe = {
                            onBuy(
                                BuyItem(
                                    id = plan.id,
                                    name = plan.name,
                                    priceMmk = plan.priceMmk,
                                    credits = plan.credits,
                                    isPack = false,
                                ),
                            )
                        },
                    )
                }

                val pack = catalog.pack
                if (pack != null) {
                    item {
                        DarkCard {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "Credit Pack",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = AppText,
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatusChip(text = "+${formatGrouped(pack.credits)} credits")
                                }
                                Text(
                                    text = AppStrings.t(
                                        "Plan မဝယ်ဘဲ credits သီးသန့် ဖြည့်နိုင်ပါတယ်။",
                                        "Top up credits without a subscription.",
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MutedText,
                                )
                                Text(
                                    text = "${formatGrouped(pack.priceMmk)} MMK",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                    ),
                                    color = AppText,
                                )
                                OutlineButton(
                                    text = AppStrings.t(
                                        "ဝယ်မယ် · ${formatGrouped(pack.credits)} credits",
                                        "Buy ${formatGrouped(pack.credits)} credits",
                                    ),
                                    onClick = {
                                        onBuy(
                                            BuyItem(
                                                id = pack.id,
                                                name = "Credit Pack",
                                                priceMmk = pack.priceMmk,
                                                credits = pack.credits,
                                                isPack = true,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }

                val costs = catalog.toolCosts
                if (costs != null) {
                    item {
                        DarkCard {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = AppStrings.t("ကိရိယာ ကုန်ကျစရိတ်", "Tool costs"),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = AppText,
                                )
                                ToolCostRow("Recap", costs.recap)
                                ToolCostRow("Subtitles", costs.subtitles)
                                ToolCostRow("AI Voiceover", costs.voiceover)
                                ToolCostRow(
                                    "" + AppStrings.t("ဘာသာပြန်", "Translate"),
                                    costs.translate,
                                )
                                ToolCostRow(
                                    AppStrings.t("ဗီဒီယို ခွဲမယ်", "Splitter"),
                                    costs.splitter,
                                )
                                ToolCostRow(
                                    AppStrings.t("အရှည်မှ အတို", "Long to Short"),
                                    costs.longToShort,
                                )
                                ToolCostRow(
                                    AppStrings.t("တရားတော် Studio", "Dhamma Studio"),
                                    costs.dhamma,
                                )
                                if (costs.longVideoSeconds > 0 &&
                                    costs.longVideoMultiplier > 1
                                ) {
                                    val minutes = costs.longVideoSeconds / 60
                                    Text(
                                        text = AppStrings.t(
                                            "$minutes မိနစ်အထိ အခြေခံ credits၊ " +
                                                "ကျော်ရင် စတင်တဲ့ 10 မိနစ်တိုင်းအတွက် " +
                                                "အခြေခံ credits ထပ်တိုးပါမယ်။ " +
                                                "လင့်ခ်က 120 မိနစ်အထိ ရပြီး " +
                                                "ရှည်ရင် ပိုကြာပါမယ်။",
                                            "Base credits up to $minutes min; " +
                                                "over that, +base credits per " +
                                                "started 10-min block. Links up " +
                                                "to 120 min; long videos take longer.",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WarningAmber,
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    DarkCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = AppStrings.t(
                                    "ရလဒ် သိမ်းဆည်းကာလ",
                                    "Result storage",
                                ),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = AppText,
                            )
                            Text(
                                text = AppStrings.t(
                                    "Server ပေါ်က ရလဒ်များ: Free/Starter 7 ရက်၊ " +
                                        "Pro/Premium 30 ရက်။ သက်တမ်းကုန်ရင် " +
                                        "အလိုအလျောက် ဖျက်ပါမယ် — " +
                                        "ဖုန်းထဲ ဒေါင်းထားတာကတော့ မပျက်ပါ။",
                                    "Results on the server: Free/Starter 7 days, " +
                                        "Pro/Premium 30 days. They are deleted " +
                                        "automatically after that — downloads " +
                                        "on your phone stay.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedText,
                            )
                        }
                    }
                }

                item {
                    PaymentNumbersCard(numbers = catalog.payment)
                }

                item {
                    OutlineButton(
                        text = AppStrings.t("ငွေပေးချေမှု မှတ်တမ်း", "Payment History"),
                        onClick = onOpenHistory,
                    )
                }

                item {
                    Text(
                        text = AppStrings.t(
                            "ငွေလွှဲပြီး screenshot တင်ပါ။ Admin စစ်ပြီး " +
                                "အတည်ပြုမှ credits ဝင်ပါမယ်။",
                            "Pay by KBZ Pay/Wave Pay, upload the screenshot, " +
                                "and credits are added after admin approval.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrentPlanCard(
    planName: String,
    credits: Int,
    expiry: String?,
    isPaid: Boolean,
    freeCredits: Int?,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(GlassBrush)
            .border(1.5.dp, AppGradient, RoundedCornerShape(22.dp))
            .padding(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = AppStrings.t("လက်ရှိ အစီအစဉ်", "Current plan"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MutedText,
                    modifier = Modifier.weight(1f),
                )
                StatusChip(text = planName)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "${formatGrouped(credits)}",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = AppText,
                )
                Text(
                    text = AppStrings.t("credits လက်ကျန်", "credits balance"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
            Text(
                text = when {
                    isPaid -> AppStrings.t(
                        "သက်တမ်း ကုန်မယ့်ရက်: ${formatExpiryDate(expiry)}",
                        "Expires: ${formatExpiryDate(expiry)}",
                    )
                    freeCredits != null -> AppStrings.t(
                        "Free အစီအစဉ် · တစ်လ " +
                            "${formatGrouped(freeCredits)} credits ရပါတယ်",
                        "Free plan · ${formatGrouped(freeCredits)} credits/month",
                    )
                    else -> AppStrings.t("Free အစီအစဉ်", "Free plan")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = BrandLavender,
            )
        }
    }
}

@Composable
private fun PlanCard(
    plan: PlanOption,
    isCurrent: Boolean,
    recapCost: Int,
    onSubscribe: () -> Unit,
) {
    val popular = plan.popular || plan.id.lowercase() == "pro"
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(GlassBrush)
            .then(
                if (popular) {
                    Modifier.border(2.dp, AppGradient, RoundedCornerShape(22.dp))
                } else {
                    Modifier.border(
                        1.dp,
                        NavyOutline.copy(alpha = 0.8f),
                        RoundedCornerShape(22.dp),
                    )
                },
            )
            .padding(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = plan.name,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = AppText,
                    modifier = Modifier.weight(1f),
                )
                if (popular) {
                    StatusChip(
                        text = AppStrings.t("လူကြိုက်များ", "Popular"),
                    )
                }
                if (isCurrent) {
                    StatusChip(text = AppStrings.t("လက်ရှိ", "Current"))
                }
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = formatGrouped(plan.priceMmk),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = AppText,
                )
                Text(
                    text = AppStrings.t("MMK / တစ်လ", "MMK / month"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            Text(
                text = AppStrings.t(
                    "တစ်လ ${formatGrouped(plan.credits)} credits",
                    "${formatGrouped(plan.credits)} credits/month",
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = BrandLavender,
            )
            if (recapCost > 0) {
                Text(
                    text = AppStrings.t(
                        "≈ Recap ${plan.credits / recapCost} ခု အထိ",
                        "≈ up to ~${plan.credits / recapCost} recaps",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
            if (isCurrent) {
                GradientButton(
                    text = AppStrings.t("လက်ရှိ အစီအစဉ်ပါ", "Current plan"),
                    onClick = {},
                    enabled = false,
                )
            } else if (popular) {
                GradientButton(
                    text = AppStrings.t(
                        "${plan.name} ဝယ်မယ်",
                        "Subscribe to ${plan.name}",
                    ),
                    onClick = onSubscribe,
                )
            } else {
                OutlineButton(
                    text = AppStrings.t(
                        "${plan.name} ဝယ်မယ်",
                        "Subscribe to ${plan.name}",
                    ),
                    onClick = onSubscribe,
                )
            }
        }
    }
}

@Composable
private fun ToolCostRow(label: String, credits: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = AppText,
            modifier = Modifier.weight(1f),
        )
        StatusChip(text = "${formatGrouped(credits)} credits")
    }
}

/**
 * KPay/WavePay numbers with copy buttons, exactly as the server sent
 * them. BOTH rows always render: a method whose number the server did
 * not send (env var unset) shows an honest "not available" state
 * instead of disappearing. No number is ever invented.
 */
@Composable
private fun PaymentNumbersCard(numbers: PaymentNumbers) {
    val context = LocalContext.current
    DarkCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = AppStrings.t(
                    "KBZ Pay / Wave Pay ဖြင့် ငွေပေးချေရန်",
                    "Pay with KBZ Pay / Wave Pay",
                ),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = AppText,
            )
            PaymentNumberRow(
                label = "KBZ Pay",
                number = numbers.kpayNumber?.takeIf { it.isNotBlank() },
                iconRes = R.drawable.kbzpay_logo,
            )
            PaymentNumberRow(
                label = "Wave Pay",
                number = numbers.wavepayNumber?.takeIf { it.isNotBlank() },
                iconRes = R.drawable.wavepay_logo,
            )
            if (!numbers.hasAny) {
                Text(
                    text = AppStrings.t(
                        "ငွေလွှဲရန် နံပါတ် မသတ်မှတ်ရသေးပါ။ Admin ကို ဆက်သွယ်ပါ။",
                        "Payment numbers are not set yet — please contact admin.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = WarningAmber,
                )
                OutlineButton(
                    text = AppStrings.t(
                        "@Linncliploginbot မှာ ဆက်သွယ်မယ်",
                        "Contact admin on @Linncliploginbot",
                    ),
                    onClick = { openLoginBot(context) },
                )
            } else {
                Text(
                    text = AppStrings.t(
                        "အထက်ပါ နံပါတ်သို့ လွှဲပြီး screenshot တင်ပါ။",
                        "Transfer to the number above, then upload " +
                            "the screenshot.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
        }
    }
}

@Composable
private fun PaymentNumberRow(label: String, number: String?, iconRes: Int) {
    val context = LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AppText.copy(alpha = 0.05f))
            .border(1.dp, NavyOutline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = label,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
            )
            if (number != null) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = AppText,
                )
            } else {
                Text(
                    text = AppStrings.t(
                        "မရသေးပါ — Admin ကို ဆက်သွယ်ပါ",
                        "Not available — contact admin",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = WarningAmber,
                )
            }
        }
        if (number != null) {
            Text(
                text = AppStrings.t("ကူးမယ်", "Copy"),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = BrandLavender,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(BrandViolet.copy(alpha = 0.20f))
                    .clickable { copyToClipboard(context, label, number) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard =
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(
        context,
        AppStrings.t("ကူးပြီးပါပြီ: $value", "Copied: $value"),
        Toast.LENGTH_SHORT,
    ).show()
}

private fun openLoginBot(context: Context) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/Linncliploginbot"))
    runCatching { context.startActivity(intent) }
}

@Composable
private fun BuyContent(
    state: PlansUiState,
    item: BuyItem,
    onSubmit: (PickedScreenshot) -> Unit,
) {
    val context = LocalContext.current
    var screenshot by remember(item.id) { mutableStateOf<PickedScreenshot?>(null) }
    var preview by remember(item.id) { mutableStateOf<Bitmap?>(null) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            screenshot = readPickedScreenshot(context, uri)
            preview = null
        }
    }

    // Small sampled preview so the user can confirm the right screenshot.
    val pickedUri = screenshot?.uri
    LaunchedEffect(pickedUri) {
        if (pickedUri == null) {
            preview = null
        } else {
            preview = withContext(Dispatchers.IO) {
                runCatching {
                    val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                    context.contentResolver.openInputStream(Uri.parse(pickedUri))
                        ?.use { input ->
                            BitmapFactory.decodeStream(input, null, options)
                        }
                }.getOrNull()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DarkCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = AppText,
                        modifier = Modifier.weight(1f),
                    )
                    StatusChip(
                        text = if (item.isPack) {
                            "+${formatGrouped(item.credits)} credits"
                        } else {
                            AppStrings.t(
                                "${formatGrouped(item.credits)} credits/တစ်လ",
                                "${formatGrouped(item.credits)} credits/month",
                            )
                        },
                    )
                }
                Text(
                    text = "${formatGrouped(item.priceMmk)} MMK",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = AppText,
                )
                Text(
                    text = AppStrings.t(
                        "၁။ KBZ Pay/Wave Pay ဖြင့် " +
                            "${formatGrouped(item.priceMmk)} MMK လွှဲပါ\n" +
                            "၂။ Screenshot ရိုက်ပါ\n" +
                            "၃။ အောက်မှာ screenshot တင်ပြီး တင်ပြပါ\n" +
                            "Admin အတည်ပြုမှ credits ဝင်ပါမယ်။",
                        "1. Transfer ${formatGrouped(item.priceMmk)} MMK " +
                            "by KBZ Pay/Wave Pay\n" +
                            "2. Take a screenshot\n" +
                            "3. Upload the screenshot below and submit\n" +
                            "Credits are added after admin approval.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            }
        }

        state.catalog?.payment?.let { numbers ->
            PaymentNumbersCard(numbers = numbers)
        }

        val shot = screenshot
        if (shot == null) {
            DashedPickerBox(
                title = AppStrings.t("Screenshot ရွေးမယ်", "Choose screenshot"),
                subtitle = AppStrings.t(
                    "ငွေလွှဲပြီးကြောင်း screenshot",
                    "Your payment screenshot",
                ),
                onClick = { picker.launch(arrayOf("image/*")) },
                chips = listOf("JPG", "PNG"),
            )
        } else {
            DarkCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val bitmap = preview
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = AppStrings.t(
                                "ငွေပေးချေမှု screenshot",
                                "Payment screenshot",
                            ),
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "${shot.displayName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppText,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = AppStrings.t("ပြောင်းမယ်", "Change"),
                            style = MaterialTheme.typography.labelLarge,
                            color = BrandLavender,
                            modifier = Modifier
                                .clickable { picker.launch(arrayOf("image/*")) }
                                .padding(6.dp),
                        )
                    }
                }
            }
        }

        state.submitError?.let { error ->
            Text(
                text = AppStrings.errorText(error),
                style = MaterialTheme.typography.bodyMedium,
                color = ErrorRed,
            )
        }

        GradientButton(
            text = if (state.isSubmitting) {
                AppStrings.t("တင်နေပါတယ်...", "Submitting...")
            } else {
                AppStrings.t("တင်မယ်", "Submit payment")
            },
            onClick = { screenshot?.let(onSubmit) },
            enabled = screenshot != null && !state.isSubmitting,
        )
        Spacer(Modifier.height(8.dp))
    }
}

/** Name/size/mime of a picked image, read the same way videos are. */
private fun readPickedScreenshot(context: Context, uri: Uri): PickedScreenshot {
    val resolver = context.contentResolver
    var displayName = "screenshot.jpg"
    var sizeBytes = 0L
    runCatching {
        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                displayName = cursor.getString(0) ?: displayName
                if (!cursor.isNull(1)) sizeBytes = cursor.getLong(1)
            }
        }
    }
    return PickedScreenshot(
        uri = uri.toString(),
        displayName = displayName,
        mimeType = resolver.getType(uri).orEmpty().ifBlank { "image/jpeg" },
        sizeBytes = sizeBytes,
    )
}

@Composable
private fun DoneContent(
    state: PlansUiState,
    onOpenHistory: () -> Unit,
    onDone: () -> Unit,
) {
    val receipt = state.lastReceipt
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        AppIcon(symbol = "⏳", size = 24.dp, tint = WarningAmber)
        Text(
            text = AppStrings.t("တင်ပြီးပါပြီ", "Payment submitted"),
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = AppText,
            textAlign = TextAlign.Center,
        )
        Text(
            text = AppStrings.t(
                "Admin စစ်ဆေးနေပါတယ်။ အတည်ပြုပြီးမှ credits ဝင်ပါမယ်။",
                "Your payment is pending admin review. Credits are " +
                    "added once it is approved.",
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MutedText,
            textAlign = TextAlign.Center,
        )
        if (receipt != null) {
            DarkCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HistoryLine(
                        AppStrings.t("အရာ", "Item"),
                        itemDisplayName(state, receipt.itemId),
                    )
                    HistoryLine(
                        AppStrings.t("ပမာဏ", "Amount"),
                        "${formatGrouped(receipt.amountMmk)} MMK",
                    )
                    HistoryLine(
                        "Credits",
                        formatGrouped(receipt.credits),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = AppStrings.t("အခြေအနေ", "Status"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedText,
                            modifier = Modifier.weight(1f),
                        )
                        PaymentStatusChip(status = receipt.status)
                    }
                }
            }
        }
        GradientButton(
            text = AppStrings.t(
                "ငွေပေးချေမှု မှတ်တမ်း ကြည့်မယ်",
                "View Payment History",
            ),
            onClick = onOpenHistory,
        )
        OutlineButton(
            text = AppStrings.t("ပြီးပြီ", "Done"),
            onClick = onDone,
        )
    }
}

@Composable
private fun HistoryContent(
    state: PlansUiState,
    onRetry: () -> Unit,
) {
    when {
        state.isLoadingPayments && !state.paymentsLoaded -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().padding(24.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CircularProgressIndicator(color = BrandLavender)
                    Text(
                        text = AppStrings.t("မှတ်တမ်း ဖွင့်နေပါတယ်...", "Loading history..."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                }
            }
        }
        state.paymentsError != null && !state.paymentsLoaded -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(32.dp))
                Text(
                    text = AppStrings.t("မှတ်တမ်း ဖွင့်မရပါ", "Could not load history"),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = AppText,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = AppStrings.errorText(state.paymentsError),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ErrorRed,
                    textAlign = TextAlign.Center,
                )
                GradientButton(
                    text = AppStrings.t("ပြန်စမ်းမယ်", "Retry"),
                    onClick = onRetry,
                )
            }
        }
        state.payments.isEmpty() -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().padding(24.dp),
            ) {
                Text(
                    text = AppStrings.t("ငွေပေးချေမှု မရှိသေးပါ။", "No payments yet."),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MutedText,
                    textAlign = TextAlign.Center,
                )
            }
        }
        else -> {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        text = AppStrings.t("ငွေပေးချေမှု မှတ်တမ်း", "Your payments"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                }
                items(state.payments) { payment ->
                    DarkCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = itemDisplayName(state, payment.itemId),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = AppText,
                                    modifier = Modifier.weight(1f),
                                )
                                PaymentStatusChip(status = payment.status)
                            }
                            HistoryLine(
                                AppStrings.t("ပမာဏ", "Amount"),
                                "${formatGrouped(payment.amountMmk)} MMK",
                            )
                            HistoryLine(
                                "Credits",
                                formatGrouped(payment.credits),
                            )
                            payment.createdAt?.let { createdAt ->
                                HistoryLine(
                                    AppStrings.t("ရက်စွဲ", "Date"),
                                    formatExpiryDate(createdAt),
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun HistoryLine(label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MutedText,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = AppText,
        )
    }
}

/** pending = amber, approved = green, rejected = red, anything else muted. */
@Composable
private fun PaymentStatusChip(status: String) {
    val color = when (status.lowercase()) {
        "approved" -> SuccessGreen
        "rejected" -> ErrorRed
        "pending" -> WarningAmber
        else -> MutedText
    }
    val label = when (status.lowercase()) {
        "approved" -> AppStrings.t("အတည်ပြု", "Approved")
        "rejected" -> AppStrings.t("ငြင်းပယ်", "Rejected")
        "pending" -> AppStrings.t("စစ်ဆေးနေ", "Pending")
        else -> status
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = color,
        )
    }
}

/** Catalog name for an item id when known; otherwise the id, prettified. */
private fun itemDisplayName(state: PlansUiState, itemId: String): String {
    val catalog = state.catalog
    catalog?.plans?.firstOrNull { it.id == itemId }?.let { return it.name }
    if (catalog?.pack?.id == itemId) return "Credit Pack"
    return when (itemId.lowercase()) {
        "pack100" -> "Credit Pack"
        else -> planDisplayName(itemId)
    }
}
