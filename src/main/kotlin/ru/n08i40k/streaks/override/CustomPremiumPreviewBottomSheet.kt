package ru.n08i40k.streaks.override

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import de.robv.android.xposed.XposedBridge
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.UserConfig
import org.telegram.tlgen.TLGen_User
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.Premium.PremiumButtonView
import org.telegram.ui.Components.Premium.PremiumPreviewBottomSheet
import org.telegram.ui.PremiumPreviewFragment
import ru.n08i40k.shim.tl.TlUser
import ru.n08i40k.streaks.override.CustomFireworksOverlay.Companion.customFireworks
import ru.n08i40k.streaks.override.CustomStarParticlesView.Companion.customParticles
import ru.n08i40k.streaks.util.`PremiumPreviewBottomSheet$buttonContainer`
import ru.n08i40k.streaks.util.isClientVersionBelow
import java.lang.reflect.Constructor

class CustomPremiumPreviewBottomSheet : PremiumPreviewBottomSheet {
    fun interface BackupImageViewAction {
        fun BackupImageView.init()
    }

    fun interface OnClickListener {
        fun CustomPremiumPreviewBottomSheet.onClick()
    }

    class Builder(
        private val fragment: BaseFragment,
        private val currentAccount: Int,
        private val user: TlUser,
        private val title: String
    ) {
        private var resourcesProvider: Theme.ResourcesProvider? = null
        private var overrideTitleIconAction: BackupImageViewAction? = null

        private var headerTitle: String? = null
        private var description: String? = null

        private var features: ArrayList<PremiumPreviewFragment.PremiumFeatureData> = arrayListOf()

        private var buttonText: String? = null
        private var buttonOnClickListener: OnClickListener? = null

        private var particlesColor: Color? = null
        private var fireworksColor: Color? = null

        fun withResourcesProvider(resourcesProvider: Theme.ResourcesProvider?) =
            this.apply {
                this.resourcesProvider = resourcesProvider
            }

        fun withTitleIcon(action: BackupImageViewAction) =
            this.apply {
                this.overrideTitleIconAction = action
            }

        fun withHeaderTitle(text: String) =
            this.apply {
                this.headerTitle = text
            }

        fun withDescription(text: String) =
            this.apply {
                this.description = text
            }

        fun withFeature(icon: Int, title: String, description: String) =
            this.apply {
                this.features.add(
                    PremiumPreviewFragment.PremiumFeatureData(
                        0,
                        icon,
                        title,
                        description
                    )
                )
            }

        fun withFeatures(features: List<PremiumPreviewFragment.PremiumFeatureData>) =
            this.apply {
                this.features.addAll(features)
            }

        fun withButton(text: String, onClickListener: OnClickListener) =
            this.apply {
                this.buttonText = text
                this.buttonOnClickListener = onClickListener
            }

        fun withParticles(accentColor: Color) =
            this.apply {
                this.particlesColor = accentColor
            }

        fun withFireworks(accentColor: Color) =
            this.apply {
                this.fireworksColor = accentColor
            }

        fun build(): CustomPremiumPreviewBottomSheet =
            create(fragment, currentAccount, user, resourcesProvider).also {
                it.setup(
                    currentAccount = currentAccount,
                    resourcesProvider = resourcesProvider,
                    overrideTitleIcon = overrideTitleIconAction,
                    title = title,
                    headerTitle = headerTitle ?: title,
                    description = description ?: "",
                    features = features,
                    buttonText = buttonText,
                    buttonOnClickListener = buttonOnClickListener,
                    particlesColor = particlesColor,
                    fireworksAccentColor = fireworksColor
                )
            }
    }

    private companion object {
        val legacyConstructor: Constructor<PremiumPreviewBottomSheet>? =
            if (isClientVersionBelow("13.5.0"))
                PremiumPreviewBottomSheet::class.java.getDeclaredConstructor(
                    BaseFragment::class.java,
                    Int::class.java,
                    TlUser.type,
                    Theme.ResourcesProvider::class.java
                )
            else
                null

        fun create(
            fragment: BaseFragment,
            currentAccount: Int,
            user: TlUser,
            resourcesProvider: Theme.ResourcesProvider?
        ): CustomPremiumPreviewBottomSheet {
            val constructor = legacyConstructor
                ?: return CustomPremiumPreviewBottomSheet(
                    fragment,
                    currentAccount,
                    user.raw as TLGen_User,
                    resourcesProvider
                )

            // тип пользователя в сигнатуре super-конструктора зависит от версии клиента
            val sheet =
                XposedBridge.allocateInstance(CustomPremiumPreviewBottomSheet::class.java)

            check(
                XposedBridge.invokeConstructor(
                    sheet,
                    constructor,
                    fragment,
                    currentAccount,
                    user.raw,
                    resourcesProvider
                )
            ) { "Failed to create PremiumPreviewBottomSheet" }

            return sheet
        }
    }

    private var title: String? = null
    private lateinit var headerTitle: String
    private lateinit var description: String

    private var particlesColor: Color? = null

    private constructor(
        fragment: BaseFragment,
        currentAccount: Int,
        user: TLGen_User,
        resourcesProvider: Theme.ResourcesProvider?
    ) : super(
        fragment,
        currentAccount,
        user,
        resourcesProvider
    )

    private fun setup(
        currentAccount: Int,
        resourcesProvider: Theme.ResourcesProvider?,
        overrideTitleIcon: BackupImageViewAction?,
        title: String,
        headerTitle: String,
        description: String,
        features: List<PremiumPreviewFragment.PremiumFeatureData>,
        buttonText: String?,
        buttonOnClickListener: OnClickListener?,
        particlesColor: Color?,
        fireworksAccentColor: Color?,
    ) {
        this.title = title
        this.headerTitle = headerTitle
        this.description = description

        this.particlesColor = particlesColor

        overrideTitleIcon?.let {
            this.overrideTitleIcon = BackupImageView(context)
                .apply { with(it) { init() } }
        }

        this.isEmojiStatus = true

        this.premiumFeatures.clear()
        this.premiumFeatures.addAll(features)

        super.rowCount = 0
        super.updateRows()

        super.recyclerListView.setOnItemClickListener { view, _ ->
            onAdditionItemClicked(view)
        }

        // в противном случае тг сам добавит строку
        if (UserConfig.getInstance(currentAccount).isPremium) {
            buttonRow = rowCount++
        }

        fireworksAccentColor
            ?.let { customFireworks(it) }

        val buttonContainer = (`PremiumPreviewBottomSheet$buttonContainer`
            .invokeExact(this as PremiumPreviewBottomSheet) as FrameLayout?)

        if (buttonContainer != null && buttonText != null && buttonOnClickListener != null) {
            buttonContainer.visibility = View.VISIBLE

            buttonContainer.setBackgroundColor(
                Theme.getColor(
                    Theme.key_dialogBackground,
                    resourcesProvider
                )
            )

            PremiumButtonView(context, false, resourcesProvider)
                .apply {
                    setButton(buttonText) {
                        with(buttonOnClickListener) {
                            this@CustomPremiumPreviewBottomSheet.onClick()
                        }
                    }
                }
                .let {
                    val buttonLayout = LayoutHelper.createFrame(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        48f,
                        Gravity.CENTER_VERTICAL,
                        16f,
                        0f,
                        16f,
                        0f
                    )

                    buttonContainer.addView(it, buttonLayout)
                }


            if (buttonContainer.parent == null) {
                val buttonContainerLayout =
                    LayoutHelper.createFrame(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        68,
                        Gravity.BOTTOM
                    )

                containerView.addView(buttonContainer, buttonContainerLayout)
            }
        }
    }

    override fun getTitle(): CharSequence? =
        this.title

    override fun needDefaultPremiumBtn() =
        false

    override fun afterCellCreated(viewType: Int, view: View) {
        if (viewType != 0)
            return

        if (this.titleView == null || this.subtitleView == null)
            return

        val title = AndroidUtilities.replaceTags(headerTitle)

        this.titleView[0].text = title
        this.titleView[1].text = title

        this.subtitleView.text = AndroidUtilities.replaceTags(description)

        val parentView = view as? FrameLayout
            ?: return

        particlesColor
            ?.let { this.customParticles(parentView, it) }

        super.afterCellCreated(viewType, view)
    }

    // idk what is this
    override fun setLastVisible(p0: Boolean) = Unit
}
