package ru.n08i40k.streaks.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.telegram.messenger.AndroidUtilities.addToClipboard
import org.telegram.messenger.AndroidUtilities.runOnUIThread
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.BottomSheet
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.LaunchActivity
import ru.n08i40k.shim.compat.PluginsControllerCompat
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.constants.Emoji
import ru.n08i40k.streaks.constants.TrustedSources
import ru.n08i40k.streaks.extension.RequestOutcome
import ru.n08i40k.streaks.extension.format
import ru.n08i40k.streaks.extension.sendRequestBlocking
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.util.AnimatedEmojiView
import ru.n08i40k.streaks.util.RawSender
import ru.n08i40k.streaks.util.dp
import ru.n08i40k.streaks.util.getClientName
import ru.n08i40k.streaks.util.getClientVersionFull
import ru.n08i40k.streaks.util.getClientVersionName

class CrashBottomSheet(
    context: Context,
    focusable: Boolean,
    p2: Boolean,
    resourcesProvider: Theme.ResourcesProvider?,
    private val message: String,
    private val exception: Throwable,
) : BottomSheet(context, focusable, p2, resourcesProvider) {

    companion object {
        private const val MAX_CAPTION_REASON_LENGTH = 512
        private const val MAX_MESSAGE_LENGTH = 4096

        fun show(message: String, exception: Throwable) {
            runOnUIThread {
                val fragment = LaunchActivity.getSafeLastFragment() ?: return@runOnUIThread

                CrashBottomSheet(
                    fragment.context,
                    focusable = true,
                    p2 = true,
                    resourcesProvider = null,
                    message = message,
                    exception = exception,
                ).show()
            }
        }

        val plugins: Collection<com.exteragram.messenger.plugins.Plugin>
            get() = try {
                PluginsControllerCompat.plugins
            } catch (_: LinkageError) {
                emptyList()
            }
    }

    class PluginsListAdapter(
        private val dataSet: Collection<com.exteragram.messenger.plugins.Plugin>,
        private val resourcesProvider: Theme.ResourcesProvider?
    ) : RecyclerView.Adapter<PluginsListAdapter.ViewHolder>() {
        class ViewHolder(
            parent: ViewGroup,
            resourcesProvider: Theme.ResourcesProvider?
        ) :
            RecyclerView.ViewHolder(
                LinearLayout(parent.context).apply {
                    layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
            ) {
            private val layout = itemView as LinearLayout

            val nameView = TextView(itemView.context).apply {
                setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
            }

            val authorView = TextView(itemView.context).apply {
                setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                isSingleLine = true
                ellipsize = android.text.TextUtils.TruncateAt.END
            }

            val idVersionView = TextView(itemView.context).apply {
                setTextColor(Theme.getColor(Theme.key_dialogTextGray3, resourcesProvider))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.MONOSPACE
            }

            init {
                layout.addView(LinearLayout(layout.context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.BOTTOM
                    addView(nameView)
                    addView(authorView)
                })

                layout.addView(idVersionView)
            }

            @SuppressLint("SetTextI18n")
            fun bind(plugin: com.exteragram.messenger.plugins.Plugin) {
                nameView.text = plugin.getName()
                authorView.text = " by ${plugin.getAuthor()}"
                idVersionView.text = "${plugin.getId()} | ${plugin.getVersion()}"
            }
        }

        override fun onCreateViewHolder(viewGroup: ViewGroup, viewType: Int): ViewHolder =
            ViewHolder(viewGroup, resourcesProvider)

        override fun onBindViewHolder(viewHolder: ViewHolder, position: Int) {
            viewHolder.bind(dataSet.elementAt(position))
        }

        override fun getItemCount(): Int = dataSet.size
    }

    private val textColor = Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider)
    private val secondaryColor = Theme.getColor(Theme.key_dialogTextGray3, resourcesProvider)
    private val errorColor = Theme.getColor(Theme.key_text_RedBold, resourcesProvider)
    private val cardColor = Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider)
    private val buttonColor = Theme.getColor(Theme.key_dialogButton, resourcesProvider)
    private val dividerColor = Theme.getColor(Theme.key_dialogGrayLine, resourcesProvider)

    init {
        setCanDismissWithTouchOutside(false)
        setCanDismissWithSwipe(false)
        setCustomView(buildContentView())
    }

    private fun buttonBackground() = RippleDrawable(
        ColorStateList.valueOf(
            Color.argb(
                31,
                Color.red(buttonColor),
                Color.green(buttonColor),
                Color.blue(buttonColor)
            )
        ),
        null,
        GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(Color.WHITE)
        },
    )

    private fun cardBackground() = GradientDrawable().apply {
        cornerRadius = dp(8).toFloat()
        setColor(cardColor)
    }

    private fun LinearLayout.addDivider() {
        addView(LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                MATCH_PARENT,
                dp(1),
            ).also {
                it.topMargin = dp(8)
                it.bottomMargin = dp(8)
            }
            background = ColorDrawable(dividerColor)
        })
    }

    private fun LinearLayout.addCard(name: String, value: String) {
        addView(LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = cardBackground()

            addView(TextView(context).apply {
                setPadding(0, 0, 0, dp(4))
                text = name
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setTextColor(secondaryColor)
                typeface = Typeface.DEFAULT_BOLD
                isAllCaps = true
            })

            addView(TextView(context).apply {
                text = value
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(textColor)
            })
        })
    }

    private fun LinearLayout.addButton(text: String, color: Int, onClick: () -> Unit) {
        addView(TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                WRAP_CONTENT,
                WRAP_CONTENT,
            )
            setPadding(dp(8), dp(4), dp(8), dp(4))
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(color)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = buttonBackground()
            setOnClickListener { onClick() }
        })
    }

    private fun buildContentView(): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(16))

            addView(LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    MATCH_PARENT,
                    WRAP_CONTENT,
                )
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL

                addView(
                    BackupImageView(context).apply {
                        AnimatedEmojiView.apply(this, Emoji.CRASH_BOTTOM_SHEET, 90)
                    },
                    LinearLayout.LayoutParams(dp(48), dp(48)).also { it.marginEnd = dp(12) },
                )

                addView(TextView(context).apply {
                    text = Strings.sheet_crash_title()
                        .let {
                            GradientSpan.fromString(
                                it,
                                intArrayOf(
                                    0xFF50A6FD.toInt(),
                                    0xFFFD32D1.toInt(),
                                    0xFFFC8030.toInt()
                                )
                            )
                        }
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setTextColor(textColor)
                    typeface = Typeface.DEFAULT_BOLD
                })
            })

            addDivider()

            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(8), 0, dp(8))

                addView(TextView(context).apply {
                    setPadding(0, 0, 0, dp(8))
                    text = Strings.sheet_crash_paragraph_reason()
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextColor(secondaryColor)
                    typeface = Typeface.DEFAULT_BOLD
                    isAllCaps = true
                })

                addView(TextView(context).apply {
                    text = message
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextColor(errorColor)
                    typeface = Typeface.DEFAULT_BOLD
                })
            })

            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(8), 0, dp(8))

                addView(TextView(context).apply {
                    setPadding(0, 0, 0, dp(8))
                    text = Strings.sheet_crash_paragraph_stack_trace()
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextColor(secondaryColor)
                    typeface = Typeface.DEFAULT_BOLD
                    isAllCaps = true
                })

                addView(HorizontalScrollView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        MATCH_PARENT,
                        WRAP_CONTENT,
                    )
                    background = cardBackground()

                    addView(TextView(context).apply {
                        setPadding(dp(8), dp(8), dp(8), dp(8))
                        text = exception.format().split("\n").take(10).joinToString("\n")
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                        setTextColor(secondaryColor)
                        typeface = Typeface.MONOSPACE
                        gravity = Gravity.START
                        setHorizontallyScrolling(true)
                    })
                })
            })

            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(8), 0, dp(16))

                addView(TextView(context).apply {
                    setPadding(0, 0, 0, dp(8))
                    text = Strings.sheet_crash_paragraph_plugins()
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextColor(secondaryColor)
                    typeface = Typeface.DEFAULT_BOLD
                    isAllCaps = true
                })

                addView(object : RecyclerView(context) {
                    private val maxH = dp(128)

                    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                        super.onMeasure(
                            widthSpec,
                            MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST)
                        )
                    }
                }.apply {
                    layoutManager = LinearLayoutManager(context)
                    adapter = PluginsListAdapter(
                        plugins.filter { it.isEnabled() },
                        resourcesProvider
                    )
                    layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
                    background = cardBackground()
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                })
            })

            addView(LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    MATCH_PARENT,
                    WRAP_CONTENT,
                )
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL

                addCard(
                    Strings.sheet_crash_info_client_version(getClientName()),
                    getClientVersionFull()
                )

                addView(View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(12), MATCH_PARENT)
                })

                addCard(
                    Strings.sheet_crash_info_plugin_version(),
                    Plugin.getVersion() ?: "unknown"
                )
            })

            addDivider()

            addView(LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    MATCH_PARENT,
                    WRAP_CONTENT,
                ).also { it.topMargin = dp(4) }
                orientation = LinearLayout.HORIZONTAL

                addButton(
                    Strings.sheet_crash_button_dismiss(),
                    secondaryColor
                ) { dismiss() }

                addView(View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
                })

                addButton(Strings.sheet_crash_button_copy(), textColor) {
                    addToClipboard(buildReportText())
                }

                addView(View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(12), MATCH_PARENT)
                })

                addButton(
                    Strings.sheet_crash_button_send(),
                    buttonColor
                ) {
                    sendCrashReport()
                }
            })
        }
    }

    private fun sendCrashReport() {
        val accountId = UserConfig.selectedAccount
        val connectionsManager = ConnectionsManager.getInstance(accountId)

        CoroutineScope(Dispatchers.IO).launch {
            val req = TLRPC.TL_contacts_resolveUsername().apply {
                username = TrustedSources.CHAT.tag
            }

            val resolvedPeer = when (val res = connectionsManager.sendRequestBlocking(req)) {
                is RequestOutcome.Success -> try {
                    res.cast<TLRPC.TL_contacts_resolvedPeer>()
                } catch (_: ClassCastException) {
                    return@launch
                }

                else -> return@launch
            }

            val chat = resolvedPeer.chats.firstOrNull() ?: return@launch

            val peer = TLRPC.TL_inputPeerChannel().apply {
                channel_id = chat.id
                access_hash = chat.access_hash
            }

            val stackTrace = exception.stackTraceToString()

            val sent = RawSender.sendDocument(
                accountId,
                peer,
                stackTrace.toByteArray(Charsets.UTF_8),
                buildReportFileName(),
                "text/plain",
                buildReportCaption(captionLengthLimit(accountId)),
            ) || RawSender.sendText(accountId, peer, buildReportFallback(stackTrace))

            if (!sent)
                return@launch

            runOnUIThread {
                LaunchActivity.getSafeLastFragment()?.presentFragment(ChatActivity.of(-chat.id))
                dismiss()
            }
        }
    }

    private fun captionLengthLimit(accountId: Int): Int {
        val messagesController = MessagesController.getInstance(accountId)

        return if (UserConfig.getInstance(accountId).isPremium)
            messagesController.captionLengthLimitPremium
        else
            messagesController.captionLengthLimitDefault
    }

    private fun buildReportCaption(limit: Int): RawSender.FormattedText {
        val text = RawSender.FormattedText()
            .text("#crash_report\n\nReason: ")
            .code(message.take(MAX_CAPTION_REASON_LENGTH))
            .text("\n\n${getClientName()} version: ")
            .code(getClientVersionName())
            .text("\nPlugin version: ")
            .code(Plugin.getVersion() ?: "unknown")
            .text("\nPlugin build date: ")
            .code(Plugin.getBuildDate())
            .text("\n\nPlugins:\n")

        val pluginLines = plugins
            .filter { it.isEnabled() }
            .map { "— ${it.getName()} by ${it.getAuthor()} (${it.getId()} | ${it.getVersion()})" }

        val available = limit - text.length
        val included = ArrayList<String>()
        var used = 0

        for ((index, line) in pluginLines.withIndex()) {
            val rest = pluginLines.size - index - 1

            val suffix =
                if (rest > 0)
                    "\n… +$rest"
                else
                    ""

            val cost = line.length +
                    if (included.isEmpty())
                        0
                    else
                        1

            if (used + cost + suffix.length > available) {
                included.add("… +${pluginLines.size - index}")
                break
            }

            included.add(line)
            used += cost
        }

        return text.blockquote(included.joinToString("\n").ifEmpty { "—" }, collapsed = true)
    }

    private fun buildReportFallback(stackTrace: String): RawSender.FormattedText {
        val text = buildReportCaption(MAX_MESSAGE_LENGTH / 2)
            .text("\n\n")

        val available = MAX_MESSAGE_LENGTH - text.length

        if (available > 0)
            text.pre(stackTrace.take(available))

        return text
    }

    private fun buildReportFileName(): String =
        "stacktrace-${Plugin.getVersion() ?: "unknown"}-${System.currentTimeMillis()}.log"

    private fun buildReportText(): String {
        val header = """
            #crash_report

            Reason: `$message`

            ${getClientName()} version: `${getClientVersionName()}`
            Plugin version: `${Plugin.getVersion() ?: "unknown"}`
            Plugin build date: `${Plugin.getBuildDate()}`
        """.trimIndent()

        val pluginsList = plugins
            .filter { it.isEnabled() }
            .map { "— ${it.getName()} by ${it.getAuthor()} (${it.getId()} | ${it.getVersion()})" }

        val plugins =
            "Plugins:\n```\n${pluginsList.joinToString("\n")}\n```"

        val trace = "```\n${exception.format()}\n```"

        return "$header\n\n${plugins}\n\nStack-trace:\n$trace"
    }
}
