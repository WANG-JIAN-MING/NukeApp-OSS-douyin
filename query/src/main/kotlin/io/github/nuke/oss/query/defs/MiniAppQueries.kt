package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.FieldQuery
import io.github.nuke.oss.query.HostClass
import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.query.QueryContext
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup
import java.lang.reflect.Modifier
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.result.FieldData

/** Mini apps and mini games, which run in processes of their own. Both have an SDK with the same shape, under other names. */
@QueryGroup("mini_app")
object MiniAppQueries {
    private const val INPUT_DIALOG = "com.minigame.merge.miniapp.game.health.ui.dialog.verifyinput.VerifyInputDialog"
    private val EVENT = arrayOf("java.lang.String", "org.json.JSONObject")

    /** The dialog that asks for the name and number of the user's identity card. */
    object RealNameDialog : HostClass(INPUT_DIALOG)
    object RealNameShown : HostMethod(INPUT_DIALOG, "void onStart()")

    /** How far the check of the identity is; 1 waits for the user. */
    object RealNameState : FieldQuery(version = 1, {
        matcher {
            declaredClass = INPUT_DIALOG
            type = "int"
            addWriteMethod { declaredClass = INPUT_DIALOG; name = "onCreate"; paramTypes("android.os.Bundle"); usingEqStrings("VERIFY_STATUS") }
        }
    })

    /** Whether a minor may play on: asked in the main process, and by the games' own manager in theirs. */
    object CheckMinor : MethodQuery(version = 1, {
        matcher {
            returnType = "boolean"
            usingStrings("Anti-Mgr", "realDispatch not idle: ", "realDispatch: invalid")
        }
    })
    object MinorChecks : HostClass("com.minigame.merge.miniapp.game.health.AntiAddictionMgr")

    /** Shows an ad in a window over the mini app. */
    object ShowPopupAd : HostMethod("com.ss.android.excitingvideo.interstitial.InterstitialSheoAdView", "void *(int, String, boolean, boolean)")

    /** The mini app that a service works for; it knows the Activity in front. */
    object AppOf : HostMethod("com.bytedance.bdp.appbase.context.service.ContextService", "com.bytedance.bdp.appbase.context.BdpAppContext *()")

    object AppCreateHandler : HostClass("com.bytedance.bdp.cpapi.impl.handler.ad.CreateVideoAdApiHandler")
    object AppOperateHandler : HostClass("com.bytedance.bdp.cpapi.impl.handler.ad.OperateVideoAdApiHandler")

    /** What the handler of a script's call asks of the service. */
    @DependsOn(AppCreateHandler::class)
    object AppCreateCall : MethodQuery(version = 1, { context -> serviceCall("com.bytedance.bdp.appbase.service.protocol.ad.AdApiService", context.superclassOf(AppCreateHandler)) })

    @DependsOn(AppOperateHandler::class)
    object AppOperateCall : MethodQuery(version = 1, { context -> serviceCall("com.bytedance.bdp.appbase.service.protocol.ad.AdApiService", context.superclassOf(AppOperateHandler)) })

    /** The service itself. The first parameter is the request, the second is told how it went. */
    @DependsOn(AppCreateCall::class)
    object AppCreateAd : MethodQuery(version = 1, { context -> implementation("com.tt.miniapphost.ad.api.AdApiServiceImpl", context, AppCreateCall) })

    @DependsOn(AppOperateCall::class)
    object AppOperateAd : MethodQuery(version = 1, { context -> implementation("com.tt.miniapphost.ad.api.AdApiServiceImpl", context, AppOperateCall) })

    /** Sends an event to the script. */
    @DependsOn(AppOperateCall::class)
    object AppSendEvent : MethodQuery(version = 1, { context ->
        matcher { declaredClass = context.parametersOf(AppOperateCall)[0]; returnType = "void"; paramTypes(*EVENT) }
    })

    @DependsOn(AppOperateCall::class)
    object AppAdId : FieldQuery(version = 1, { context ->
        val request = context.parametersOf(AppOperateCall)[0]
        matcher {
            declaredClass = request
            type = "java.lang.String"
            addReadMethod { declaredClass = request; returnType = "void"; paramTypes(*EVENT) }
        }
    })

    /** What to do with the ad: the only String that the service reads and that is not final. */
    @DependsOn(AppOperateCall::class)
    object AppAction : FieldQuery(version = 1, { context ->
        matcher {
            declaredClass = context.parametersOf(AppOperateCall)[0]
            type = "java.lang.String"
            addReadMethod { returnType = "void"; paramCount = 2; usingEqStrings("G_Ad.Video.Impl", "operateVideoAd") }
        }
    }) {
        override fun accepts(field: FieldData): Boolean = !Modifier.isFinal(field.modifiers)
    }

    @DependsOn(AppOperateCall::class)
    object AppSucceed : MethodQuery(version = 1, { context ->
        matcher {
            declaredClass = context.parametersOf(AppOperateCall)[1]
            returnType = "void"
            paramCount = 0
            addCaller { usingEqStrings("G_Ad.Video.Impl", "createVideoAd") }
        }
    })

    /** Takes two numbers and two texts, in one order for apps and in another for games. */
    @DependsOn(AppOperateCall::class)
    object AppFail : MethodQuery(version = 1, { context -> failure(context.parametersOf(AppOperateCall)[1]) })

    object GameCreateHandler : HostClass("com.bytedance.minigame.merge.cpapi.impl.handler.ad.CreateVideoAdApiHandler")
    object GameOperateHandler : HostClass("com.bytedance.minigame.merge.cpapi.impl.handler.ad.OperateVideoAdApiHandler")

    /** What the handler of a script's call asks of the service. */
    @DependsOn(GameCreateHandler::class)
    object GameCreateCall : MethodQuery(version = 1, { context -> serviceCall("com.bytedance.minigame.merge.appbase.service.protocol.ad.AdApiService", context.superclassOf(GameCreateHandler)) })

    @DependsOn(GameOperateHandler::class)
    object GameOperateCall : MethodQuery(version = 1, { context -> serviceCall("com.bytedance.minigame.merge.appbase.service.protocol.ad.AdApiService", context.superclassOf(GameOperateHandler)) })

    /** The service itself. The first parameter is the request, the second is told how it went. */
    @DependsOn(GameCreateCall::class)
    object GameCreateAd : MethodQuery(version = 1, { context -> implementation("com.minigame.merge.miniapp.ad.AdApiServiceImpl", context, GameCreateCall) })

    @DependsOn(GameOperateCall::class)
    object GameOperateAd : MethodQuery(version = 1, { context -> implementation("com.minigame.merge.miniapp.ad.AdApiServiceImpl", context, GameOperateCall) })

    /** Sends an event to the script. */
    @DependsOn(GameOperateCall::class)
    object GameSendEvent : MethodQuery(version = 1, { context ->
        matcher { declaredClass = context.parametersOf(GameOperateCall)[0]; returnType = "void"; paramTypes(*EVENT) }
    })

    @DependsOn(GameOperateCall::class)
    object GameAdId : FieldQuery(version = 1, { context ->
        val request = context.parametersOf(GameOperateCall)[0]
        matcher {
            declaredClass = request
            type = "java.lang.String"
            addReadMethod { declaredClass = request; returnType = "void"; paramTypes(*EVENT) }
        }
    })

    /** What to do with the ad: the only String that the service reads and that is not final. */
    @DependsOn(GameOperateCall::class)
    object GameAction : FieldQuery(version = 1, { context ->
        matcher {
            declaredClass = context.parametersOf(GameOperateCall)[0]
            type = "java.lang.String"
            addReadMethod { returnType = "void"; paramCount = 2; usingEqStrings("VideoAdServiceImplPangolin", "operateVideoAd") }
        }
    }) {
        override fun accepts(field: FieldData): Boolean = !Modifier.isFinal(field.modifiers)
    }

    @DependsOn(GameOperateCall::class)
    object GameSucceed : MethodQuery(version = 1, { context ->
        matcher { declaredClass = context.parametersOf(GameOperateCall)[1]; returnType = "void"; paramTypes("java.lang.Object") }
    })

    /** Takes two numbers and two texts, in one order for apps and in another for games. */
    @DependsOn(GameOperateCall::class)
    object GameFail : MethodQuery(version = 1, { context -> failure(context.parametersOf(GameOperateCall)[1]) })

    private fun FindMethod.serviceCall(service: String, handler: String) {
        matcher { declaredClass = service; returnType = "void"; paramCount = 2; addCaller { declaredClass = handler } }
    }

    private fun FindMethod.implementation(owner: String, context: QueryContext, call: MethodQuery) {
        matcher { declaredClass = owner; name = context.nameOf(call); returnType = "void"; paramTypes(*context.parametersOf(call).toTypedArray()) }
    }

    private fun FindMethod.failure(callback: String) {
        matcher { declaredClass = callback; modifiers(Modifier.ABSTRACT); returnType = "void"; paramTypes("int", "int", "java.lang.String", "java.lang.String") }
    }
}
