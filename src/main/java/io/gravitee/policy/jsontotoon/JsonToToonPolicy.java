/*
 * Copyright © 2015 The Gravitee team (http://gravitee.io)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.gravitee.policy.jsontotoon;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.toonformat.jtoon.DecodeOptions;
import dev.toonformat.jtoon.EncodeOptions;
import dev.toonformat.jtoon.JToon;
import io.gravitee.common.http.HttpStatusCode;
import io.gravitee.gateway.api.buffer.Buffer;
import io.gravitee.gateway.api.http.HttpHeaderNames;
import io.gravitee.gateway.api.http.HttpHeaders;
import io.gravitee.gateway.reactive.api.ExecutionFailure;
import io.gravitee.gateway.reactive.api.context.http.HttpMessageExecutionContext;
import io.gravitee.gateway.reactive.api.context.http.HttpPlainExecutionContext;
import io.gravitee.gateway.reactive.api.message.Message;
import io.gravitee.gateway.reactive.api.policy.http.HttpPolicy;
import io.gravitee.policy.jsontotoon.configuration.JsonToToonPolicyConfiguration;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Maybe;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.Map;

public class JsonToToonPolicy implements HttpPolicy {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TEXT_TOON = "text/toon";
    private static final String APPLICATION_JSON = "application/json";
    private final JsonToToonPolicyConfiguration configuration;

    public JsonToToonPolicy(JsonToToonPolicyConfiguration configuration) {
        this.configuration = configuration;
    }

    @Override
    public String id() {
        return "json-to-toon";
    }

    @Override
    public Completable onRequest(HttpPlainExecutionContext ctx) {
        return ctx.request().onBody(body -> applyConversion(body, ctx, ctx.request().headers()));
    }

    @Override
    public Completable onResponse(HttpPlainExecutionContext ctx) {
        return ctx.response().onBody(body -> applyConversion(body, ctx, ctx.response().headers()));
    }

    private Maybe<Buffer> applyConversion(Maybe<Buffer> body, HttpPlainExecutionContext ctx, HttpHeaders headers) {
        return body
            .flatMap(buffer -> {
                if (buffer != null && buffer.length() > 0) {
                    return Maybe.fromCallable(() -> Buffer.buffer(convert(buffer.toString())));
                }
                return Maybe.empty();
            })
            .doOnSuccess(buffer -> setContentHeaders(headers, buffer.length()))
            .onErrorResumeNext(ioe ->
                ctx.interruptBodyWith(
                    new ExecutionFailure(HttpStatusCode.INTERNAL_SERVER_ERROR_500)
                        .key("JSON_TO_TOON_ERROR")
                        .message("Unable to perform conversion")
                        .cause(ioe)
                )
            );
    }

    @Override
    public Completable onMessageRequest(HttpMessageExecutionContext ctx) {
        return ctx.request().onMessage(message -> transformMessage(message, ctx));
    }

    @Override
    public Completable onMessageResponse(HttpMessageExecutionContext ctx) {
        return ctx.response().onMessage(message -> transformMessage(message, ctx));
    }

    private Maybe<Message> transformMessage(Message message, HttpMessageExecutionContext ctx) {
        if (message.content() == null) {
            return Maybe.just(message);
        }

        return Maybe.fromCallable(() -> {
            String content = message.content().toString();
            String transformedContent = convert(content);
            Buffer buffer = Buffer.buffer(transformedContent);
            setContentHeaders(message.headers(), buffer.length());
            return message.content(buffer);
        }).onErrorResumeNext(ioe ->
            ctx.interruptMessageWith(
                new ExecutionFailure(HttpStatusCode.INTERNAL_SERVER_ERROR_500)
                    .key("JSON_TO_TOON_ERROR")
                    .message("Unable to perform conversion")
                    .cause(ioe)
            )
        );
    }

    private void setContentHeaders(HttpHeaders headers, int contentLength) {
        if (configuration.getConversion() == JsonToToonPolicyConfiguration.Conversion.JSON_TO_TOON) {
            headers.set(HttpHeaderNames.CONTENT_TYPE, TEXT_TOON);
        } else if (configuration.getConversion() == JsonToToonPolicyConfiguration.Conversion.TOON_TO_JSON) {
            headers.set(HttpHeaderNames.CONTENT_TYPE, APPLICATION_JSON);
        }
        headers.set(HttpHeaderNames.CONTENT_LENGTH, Integer.toString(contentLength));
    }

    private String convert(String content) throws Exception {
        JsonToToonPolicyConfiguration.Conversion conversion = configuration.getConversion();

        if (conversion == JsonToToonPolicyConfiguration.Conversion.JSON_TO_TOON) {
            EncodeOptions options = new EncodeOptions(
                configuration.getIndent(),
                configuration.getDelimiter(),
                configuration.getFlatten(),
                configuration.getFlattenDepth()
            );
            checkJsonNestingDepth(content, configuration.getMaxNestingDepth());
            return JToon.encodeJson(content, options);
        } else if (conversion == JsonToToonPolicyConfiguration.Conversion.TOON_TO_JSON) {
            DecodeOptions options = new DecodeOptions(
                configuration.getIndent(),
                configuration.getDelimiter(),
                configuration.isStrict(),
                configuration.getExpandPaths(),
                configuration.getMaxNestingDepth(),
                DecodeOptions.DEFAULT_MAX_ARRAY_SIZE,
                DecodeOptions.DEFAULT_MAX_STRING_LENGTH
            );
            checkNestingDepth(content, options.indent(), configuration.getMaxNestingDepth());
            Object decoded = JToon.decode(content, options);
            checkDecodedDepth(decoded, configuration.getMaxNestingDepth());
            if (configuration.isPrettyPrint()) {
                return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(decoded);
            }
            return MAPPER.writeValueAsString(decoded);
        }
        return content;
    }

    /**
     * Rejects a JSON document whose objects or arrays are nested deeper than {@code maxDepth} levels, the
     * outermost container being level 0, before the encoder sees it.
     * The encoder recurses once per level, and the Jackson reader it uses has a limit of its own far above
     * this one, so a deep enough document exhausts the thread stack during the encode.
     * Braces and brackets inside strings do not count, escaped quotes included. A malformed document is left
     * to the encoder, which reports it.
     */
    private static void checkJsonNestingDepth(String json, int maxDepth) {
        int depth = -1;
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
            } else if (c == '"') {
                inString = true;
            } else if (c == '{' || c == '[') {
                depth++;
                if (depth > maxDepth) {
                    throw nestingDepthExceeded(maxDepth);
                }
            } else if (c == '}' || c == ']') {
                depth--;
            }
        }
    }

    /**
     * Rejects a TOON document whose indentation goes deeper than {@code maxDepth} levels, before the decoder
     * sees it.
     * {@link DecodeOptions#maxDepth()} does not replace this check: jtoon only counts object nesting, in its
     * {@code ObjectDecoder}, so arrays and list items recurse without being counted, and a deep enough list
     * exhausts the thread stack during the decode. Indentation bounds them, one level per nesting step.
     * The level of a line is computed like the decoder does: leading spaces divided by the indent size.
     * Blank lines are ignored, as the decoder gives them level 0.
     */
    private static void checkNestingDepth(String toon, int indent, int maxDepth) {
        int indentSize = Math.max(1, indent);
        int leadingSpaces = 0;
        boolean inIndentation = true;
        boolean lineChecked = false;
        for (int i = 0; i < toon.length(); i++) {
            char c = toon.charAt(i);
            if (c == '\n') {
                leadingSpaces = 0;
                inIndentation = true;
                lineChecked = false;
            } else if (inIndentation && c == ' ') {
                leadingSpaces++;
            } else {
                inIndentation = false;
                if (!lineChecked && !Character.isWhitespace(c)) {
                    lineChecked = true;
                    if (leadingSpaces / indentSize > maxDepth) {
                        throw nestingDepthExceeded(maxDepth);
                    }
                }
            }
        }
    }

    /**
     * Rejects a decoded value whose objects or arrays are nested deeper than {@code maxDepth} levels, the root
     * container being level 0.
     * Path expansion turns a dotted key into nested objects without any indentation, so the decoded value can be
     * deeper than the document's indentation, and the JSON writer recurses once per level.
     * {@link DecodeOptions#maxDepth()} does not replace this check either: jtoon expands a dotted key in a loop,
     * in {@code KeyDecoder}, without counting the segments, so a single line can carry any depth past it.
     * Every object and every array counts as a level, like the writer, so a document whose deepest line holds an
     * array reaches the limit one indentation level earlier than one made of objects only.
     * The walk is iterative so that it cannot exhaust the stack itself.
     */
    private static void checkDecodedDepth(Object decoded, int maxDepth) {
        Deque<Nested> pending = new ArrayDeque<>();
        pending.push(new Nested(decoded, 0));
        while (!pending.isEmpty()) {
            Nested current = pending.pop();
            Collection<?> children;
            if (current.value() instanceof Map<?, ?> map) {
                children = map.values();
            } else if (current.value() instanceof Collection<?> collection) {
                children = collection;
            } else {
                continue;
            }
            if (current.depth() > maxDepth) {
                throw nestingDepthExceeded(maxDepth);
            }
            for (Object child : children) {
                pending.push(new Nested(child, current.depth() + 1));
            }
        }
    }

    private static IllegalArgumentException nestingDepthExceeded(int maxDepth) {
        return new IllegalArgumentException("Nesting depth exceeds " + maxDepth + " levels");
    }

    private record Nested(Object value, int depth) {}
}
