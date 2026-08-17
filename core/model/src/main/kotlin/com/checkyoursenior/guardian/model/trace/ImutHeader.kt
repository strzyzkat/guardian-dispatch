@file:UseSerializers(SensorChannelAsCode::class)

package com.checkyoursenior.guardian.model.trace

import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SuppressionReason
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

@Serializable
data class ImutHeader(
    @SerialName("imut") val version: Int = 1,
    val id: String,
    val label: String,
    @SerialName("class") val traceClass: ImutClass,
    val seed: Long = 0,
    val generator: String,
    val contract: String,
    @SerialName("t0_ns") val t0Nanos: Long,
    @SerialName("duration_ns") val durationNanos: Long,
    val channels: List<SensorChannel>,
    val device: ImutDevice,
    val events: List<ImutEvent> = emptyList(),
    val expect: ImutExpectation,
    val tags: List<String> = emptyList(),
    val params: JsonObject = JsonObject(emptyMap()),
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val app: ImutApp? = null,
)

@Serializable
enum class ImutClass { FALL, DROP, ADL, FALSE_POSITIVE, EDGE, UNKNOWN }

@Serializable
enum class ImutOutcome { ALARM, NO_ALARM }

@Serializable
enum class ImutEventType { FREEFALL_START, FREEFALL_END, IMPACT, IMMOBILITY_START, ALARM, CANCEL }

@Serializable
data class ImutDevice(
    val id: String,
    val sensors: List<ImutSensorSpec>,
)

@Serializable
data class ImutSensorSpec(
    @SerialName("ch") val channel: SensorChannel,
    val maxRange: Float,
    val resolution: Float,
    val maxRateHz: Float,
    @SerialName("fifo") val fifoMaxEventCount: Int = 0,
    val noiseSigma: Float = 0f,
    @SerialName("wakeUp") val isWakeUpSensor: Boolean = false,
)

@Serializable
data class ImutEvent(
    @SerialName("t_ns") val timestampNanos: Long,
    val type: ImutEventType,
    val note: String? = null,
)

@Serializable
data class ImutExpectation(
    val outcome: ImutOutcome,
    val reason: SuppressionReason? = null,
)

@Serializable
data class ImutApp(
    val verdict: String,
    val fallConfidence: Float,
    val dropConfidence: Float,
    val explanation: String,
    val profile: String,
    val achievedRateHz: Float,
)

internal object SensorChannelAsCode : KSerializer<SensorChannel> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("com.checkyoursenior.contract.SensorChannel.code", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: SensorChannel) = encoder.encodeString(value.code)

    override fun deserialize(decoder: Decoder): SensorChannel =
        SensorChannel.fromCode(decoder.decodeString())
}

object Imut {
    private val JSON = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    fun encodeHeader(header: ImutHeader): String =
        JSON.encodeToString(ImutHeader.serializer(), header)

    fun decodeHeader(json: String): ImutHeader =
        JSON.decodeFromString(ImutHeader.serializer(), json)
}
