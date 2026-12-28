package com.ss.android.ugc.aweme.im.sdk.chat.model

open class BaseContent {
    @JvmField var answered: String? = null
}

/** As much of Douyin's class as the features read. */
class AudioContent : BaseContent() {
    @JvmField var duration = 0L
    @JvmField var url: Any? = null
    @JvmField var md5: String? = null
}
