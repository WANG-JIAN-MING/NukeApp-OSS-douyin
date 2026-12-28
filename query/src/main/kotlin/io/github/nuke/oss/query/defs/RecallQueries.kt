package io.github.nuke.oss.query.defs

import io.github.nuke.oss.query.HostMethod
import io.github.nuke.oss.query.MethodQuery
import io.github.nuke.oss.runtime.annotation.DependsOn
import io.github.nuke.oss.runtime.annotation.QueryGroup

/**
 * What the IM SDK does when somebody takes a message back. Commands come one by one and work on the database, or in batches
 * and work on what will be saved.
 */
@QueryGroup("recall")
object RecallQueries {
    private const val BODY = "com.bytedance.im.core.proto.MessageBody"
    private const val COMMAND = "com.bytedance.im.core.model.CommandMessage"
    private const val BATCH = "com.bytedance.im.core.internal.data.save.bean.CommonPreSaveData"
    private const val STORE = "com.bytedance.im.core.db.delegate.IIMMsgDaoDelegate"

    object IsRecalled : HostMethod(MessageQueries.MESSAGE, "boolean isRecalled()")

    /** The command itself, and a change of a message's extras, which may say the same. */
    object Recall : MethodQuery(version = 1, {
        matcher { paramTypes("int", COMMAND, BODY); usingEqStrings("handleRecallMessage local msg is null", "recall msg execute fail") }
    })
    object ChangeExtras : MethodQuery(version = 1, {
        matcher { paramTypes("int", COMMAND, BODY); usingEqStrings("update message ext fail", "s:is_recalled") }
    })
    object BatchRecall : MethodQuery(version = 1, {
        matcher { returnType = BATCH; paramTypes(BATCH, BODY, COMMAND); usingEqStrings("handleRecallMessage local msg is null") }
    })
    object BatchChangeExtras : MethodQuery(version = 1, {
        matcher { returnType = BATCH; paramTypes(BATCH, BODY, COMMAND); usingEqStrings("s:server_message_id", "s:is_recalled", "a:s_rip_media") }
    })

    /** The message that a command is about, by either of its ids. */
    @DependsOn(Recall::class)
    object ByUuid : MethodQuery(version = 1, { context ->
        matcher { declaredClass = STORE; returnType = MessageQueries.MESSAGE; paramTypes("java.lang.String"); addCaller(context.descriptor(Recall)) }
    })

    @DependsOn(Recall::class)
    object ById : MethodQuery(version = 1, { context ->
        matcher { declaredClass = STORE; returnType = MessageQueries.MESSAGE; paramTypes("long"); addCaller(context.descriptor(Recall)) }
    })

    @DependsOn(BatchRecall::class)
    object BatchByUuid : MethodQuery(version = 1, { context ->
        matcher { returnType = MessageQueries.MESSAGE; paramTypes("java.lang.String", "java.lang.String"); addCaller(context.descriptor(BatchRecall)) }
    })

    @DependsOn(BatchRecall::class)
    object BatchById : MethodQuery(version = 1, { context ->
        matcher { returnType = MessageQueries.MESSAGE; paramTypes("long", "java.lang.String"); addCaller(context.descriptor(BatchRecall)) }
    })

    /** Remember the command, so that it does not come again. */
    @DependsOn(Recall::class)
    object KeepCommand : MethodQuery(version = 1, { context ->
        matcher { returnType = "void"; paramTypes(BODY, "java.lang.String"); addCaller(context.descriptor(Recall)) }
    })

    @DependsOn(BatchRecall::class)
    object BatchKeepCommand : MethodQuery(version = 1, { context ->
        matcher { returnType = "void"; paramTypes(BATCH, "java.lang.String", BODY); addCaller(context.descriptor(BatchRecall)) }
    })

    /** Say that a command was carried out: on what [Recall] returns, or on the object that handles the batch. */
    @DependsOn(Recall::class)
    object Finish : MethodQuery(version = 1, { context ->
        matcher { declaredClass = context.returnTypeOf(Recall); returnType = "void"; paramCount = 1; addCaller(context.descriptor(Recall)) }
    })

    @DependsOn(BatchRecall::class)
    object BatchFinish : MethodQuery(version = 1, { context ->
        matcher { returnType = "void"; paramTypes("boolean"); addCaller(context.descriptor(BatchRecall)) }
    })
}
