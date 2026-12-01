package io.arconia.observation.opentelemetry.ai.openlit;

import io.arconia.core.annotations.Incubating;

/**
 * Semantic convention attribute keys for OpenLIT that differ from the OTel GenAI spec.
 *
 * @see <a href="https://github.com/openlit/openlit">OpenLIT</a>
 */
@Incubating
public final class OpenLitAttributes {

    /**
     * Whether the request is a streaming request.
     * <p>
     * Note: the OpenLIT UI reads {@code gen_ai.request.is_stream}, although the OpenLIT
     * Python SDK has moved to {@code gen_ai.request.stream}.
     */
    public static final String GEN_AI_REQUEST_IS_STREAM = "gen_ai.request.is_stream";

    /**
     * The number of dimensions requested for the embedding.
     * <p>
     * Note: The OpenLIT UI reads {@code gen_ai.request.embedding_dimension}, while the OpenTelemetry
     * flavor uses {@code gen_ai.embeddings.dimension.count}.
     */
    public static final String GEN_AI_REQUEST_EMBEDDING_DIMENSION = "gen_ai.request.embedding_dimension";

    /**
     * The size of the generated image (e.g. {@code 1024x1024}).
     * <p>
     * Note: The OpenLIT UI reads {@code gen_ai.request.image_size} (underscore-separated),
     * while the OTel base uses {@code gen_ai.request.image.size} (dot-separated).
     */
    public static final String GEN_AI_REQUEST_IMAGE_SIZE = "gen_ai.request.image_size";

    /**
     * The style of the generated image.
     * <p>
     * Note: The OpenLIT UI reads {@code gen_ai.request.image_style} (underscore-separated),
     * while the OTel base uses {@code gen_ai.request.image.style} (dot-separated).
     */
    public static final String GEN_AI_REQUEST_IMAGE_STYLE = "gen_ai.request.image_style";

    /**
     * The voice of the generated speech.
     * <p>
     * Note: The OpenLIT UI reads {@code gen_ai.request.audio_voice} (underscore-separated),
     * while Spring AI records {@code gen_ai.request.audio.voice} (dot-separated).
     */
    public static final String GEN_AI_REQUEST_AUDIO_VOICE = "gen_ai.request.audio_voice";
    /**
     * The audio format of the generated speech.
     * <p>
     * Note: The OpenLIT UI reads {@code gen_ai.request.audio_response_format} (underscore-separated),
     * while Spring AI records {@code gen_ai.request.audio.response_format} (dot-separated).
     */
    public static final String GEN_AI_REQUEST_AUDIO_RESPONSE_FORMAT = "gen_ai.request.audio_response_format";
    /**
     * The speed of the generated speech.
     * <p>
     * Note: The OpenLIT UI reads {@code gen_ai.request.audio_speed} (underscore-separated),
     * while Spring AI records {@code gen_ai.request.audio.speed} (dot-separated).
     */
    public static final String GEN_AI_REQUEST_AUDIO_SPEED = "gen_ai.request.audio_speed";
    /**
     * The reasoning of the model, as text.
     * <p>
     * Note: The OpenLIT UI shows the reasoning only from this attribute, ignoring the reasoning
     * parts of {@code gen_ai.output.messages}.
     */
    public static final String GEN_AI_CONTENT_REASONING = "gen_ai.content.reasoning";

    private OpenLitAttributes() {
    }

}
