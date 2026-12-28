package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup

/** What the user sees and touches in a chat. */
@QueryGroup("chat_screen")
object ChatScreenQueries {
    private const val ADAPTER = "com.ss.android.ugc.aweme.im.business.chat.msgcell.common.CellComposeAdapter"
    private const val MEDIA_MODEL = "com.ss.android.ugc.aweme.im.business.mediaselectpage.choose.viewmodel.MediaChooseViewModel2"
    private const val CHECK_BOX = "com.bytedance.dux.widget.DuxCheckBox"
    private const val TAB = "com.ss.android.ugc.aweme.homepage.tab.ui.bottom.BottomTab"

    object Message : HostClass(MessageQueries.MESSAGE)
    object NewMessage : HostMethod(MessageQueries.MESSAGE, "<init>()")

    /** The adapter of the list of messages; its constructors take what holds the messages second. */
    object Adapter : HostClass(ADAPTER)
    object CreateRow : HostMethod(ADAPTER, "* onCreateViewHolder(*, int)")
    object BindRow : HostMethod(ADAPTER, "void onBindViewHolder(*, int, java.util.List)")

    /** Some rows are drawn by an engine of Douyin's own in a view that ignores its padding. */
    object MeasureDrawnRow : HostMethod("com.ss.android.ugc.aweme.im.flareui.host.FlareUIHostView", "void onMeasure(int, int)")

    /** The step of the IM SDK that sends a message, by what it logs when there is nothing in it. */
    object SendStep : MethodQuery(version = 1, {
        matcher {
            paramCount = 5
            usingEqStrings("sendMessage msg.contentObj == null && msg.content == null")
        }
    })

    /** A method of the object behind an open chat. */
    object ChatLogic : MethodQuery(version = 1, {
        matcher { usingStrings("notifyDataSetChanged from: ", ", makeUiCacheInvalid: ", " mAdapterController.getSize(): ") }
    })

    /** What "reply" does in the menu of a message. Newer versions also want to know where the user tapped. */
    object Reply : MethodQuery(version = 1, {
        matcher {
            declaredClass { usingEqStrings("LongClickDataProvider") }
            returnType = "void"
            addAnyOf { paramTypes(MessageQueries.MESSAGE, "boolean") }
            addAnyOf { paramTypes(MessageQueries.MESSAGE, "java.lang.String", "boolean") }
        }
    })

    /** The state of a page to choose pictures on, and its switch for originals, which the small album of a chat calls by name. */
    object NewMediaModel : HostMethod(MEDIA_MODEL, "<init>()")
    object SetOriginal : MethodQuery(version = 1, {
        matcher {
            declaredClass = MEDIA_MODEL
            returnType = "void"
            paramTypes("boolean")
            addCaller { declaredClass = "com.ss.android.ugc.aweme.im.business.chat.feature.quickalbum.AlbumQuickSendLogic"; name = "setSendRaw" }
        }
    })

    /** Opens the album, which turns originals off, and gives its state. */
    object InitAlbum : MethodQuery(version = 1, {
        matcher {
            returnType = "void"
            paramCount = 0
            usingEqStrings("extra_choose_parameters")
            addInvoke { declaredClass = MEDIA_MODEL; returnType = "void"; paramTypes("boolean") }
        }
    })

    @DependsOn(InitAlbum::class)
    object AlbumModel : MethodQuery(version = 1, { context ->
        matcher { declaredClass = context.ownerOf(InitAlbum); returnType = MEDIA_MODEL; paramCount = 0 }
    })

    /** The page to choose pictures on in a chat with a shop makes the row with its check box itself. */
    object ShopPicker : HostClass("com.ss.android.ugc.aweme.ecommerce.im.choosemedia.ECommerceIMMediaChooseActivity")
    object ShopPickerOriginal : MethodQuery(version = 1, {
        matcher {
            returnType = "android.view.ViewGroup"
            paramTypes("android.view.ViewGroup")
            addInvoke { declaredClass = CHECK_BOX; name = "setChecked" }
            addInvoke { declaredClass = CHECK_BOX; name = "setOnCheckedChangeListener" }
        }
    })
    object SetChecked : HostMethod(CHECK_BOX, "void setChecked(boolean)")

    /** A tab of the bar at the bottom. */
    object NewTab : HostMethod(TAB, "<init>(android.content.Context, String, boolean)")
    object TabId : HostMethod(TAB, "String getCurrentTabId()")
    object TabView : HostMethod(TAB, "* getView()")
}
