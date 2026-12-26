package io.github.nuke.oss.capability

import io.github.nuke.oss.capability.codec.Codec
import io.github.nuke.oss.capability.codec.DecodeException
import io.github.nuke.oss.capability.codec.StrictJson
import io.github.nuke.oss.capability.spec.account.GetAccount
import io.github.nuke.oss.generated.capability.api.GeneratedCodecs
import io.github.nuke.oss.generated.capability.api.GeneratedContracts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GeneratedCodecsTest {
    private fun <T> read(codec: Codec<T>, json: String): T = codec.decode(StrictJson.parseObject(json), "$")

    private fun problem(codec: Codec<*>, json: String) = assertThrows(DecodeException::class.java) { read(codec, json) }.message

    @Test fun modelsSurviveARoundTrip() {
        val codec = GeneratedCodecs.GetAccount_Response
        for (value in listOf(GetAccount.Response("9007199254740993", "a \"\n", "MS4"), GetAccount.Response("1", null, null))) {
            assertEquals(value, read(codec, codec.encode(value).toString()))
        }
    }

    @Test fun problemsNameTheField() {
        val codec = GeneratedCodecs.GetAccount_Response
        assertEquals("$.uid: is required", problem(codec, "{\"nickname\":null}"))
        assertEquals("$.uid: expected a string", problem(codec, "{\"uid\":1}"))
        assertEquals("$: unknown field \"x\"", problem(codec, "{\"uid\":\"1\",\"x\":1}"))
    }

    @Test fun schemasAreObjects() {
        for (c in GeneratedContracts.capabilities) {
            for (schema in listOf(c.inputSchema, c.outputSchema)) assertEquals("object", StrictJson.parseObject(schema).getString("type"))
        }
    }
}
