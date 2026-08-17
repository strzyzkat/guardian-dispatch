package com.checkyoursenior.guardian.data.persistence.trace

import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.guardian.model.trace.Imut
import com.checkyoursenior.guardian.model.trace.ImutHeader
import java.io.Writer
import java.util.Locale

class ImutTraceWriter {
    fun write(
        sink: Writer,
        samples: List<ImuSample>,
        header: ImutHeader,
        comments: List<String> = emptyList(),
    ) {
        val out = StringBuilder(estimatedSize(samples.size))
        out.append(MAGIC).append(Imut.encodeHeader(header)).append('\n')
        comments.forEach { comment -> out.append(COMMENT_PREFIX).append(comment).append('\n') }
        samples.sortedWith(SAMPLE_ORDER).forEach { sample -> out.appendSample(sample, header.t0Nanos) }
        sink.write(out.toString())
    }

    private fun StringBuilder.appendSample(sample: ImuSample, t0Nanos: Long) {
        append(sample.timestampNanos - t0Nanos).append(',')
        append(sample.channel.code)
        append(',').append(sample.v0.toFixed())
        append(',').append(sample.v1.toFixed())
        append(',').append(sample.v2.toFixed())
        append('\n')
    }

    private fun Float.toFixed(): String {
        require(isFinite()) {
            "a .imut sample value must be finite; $this cannot be written with six fractional digits"
        }
        return String.format(Locale.ROOT, FIXED_SIX, this)
    }

    private companion object {
        const val MAGIC = "#!imut/1 "

        const val COMMENT_PREFIX = "# "

        const val FIXED_SIX = "%.6f"

        val SAMPLE_ORDER: Comparator<ImuSample> =
            compareBy({ it.timestampNanos }, { it.channel.code })

        const val ESTIMATED_BYTES_PER_LINE = 40
        const val ESTIMATED_HEADER_BYTES = 2_048

        fun estimatedSize(sampleCount: Int) =
            ESTIMATED_HEADER_BYTES + sampleCount * ESTIMATED_BYTES_PER_LINE
    }
}
