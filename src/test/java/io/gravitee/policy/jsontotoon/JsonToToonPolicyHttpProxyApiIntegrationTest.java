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

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import dev.toonformat.jtoon.JToon;
import io.gravitee.apim.gateway.tests.sdk.AbstractPolicyTest;
import io.gravitee.apim.gateway.tests.sdk.annotations.DeployApi;
import io.gravitee.apim.gateway.tests.sdk.annotations.GatewayTest;
import io.gravitee.apim.gateway.tests.sdk.connector.EndpointBuilder;
import io.gravitee.apim.gateway.tests.sdk.connector.EntrypointBuilder;
import io.gravitee.common.http.HttpStatusCode;
import io.gravitee.plugin.endpoint.EndpointConnectorPlugin;
import io.gravitee.plugin.endpoint.http.proxy.HttpProxyEndpointConnectorFactory;
import io.gravitee.plugin.entrypoint.EntrypointConnectorPlugin;
import io.gravitee.plugin.entrypoint.http.proxy.HttpProxyEntrypointConnectorFactory;
import io.gravitee.policy.jsontotoon.configuration.JsonToToonPolicyConfiguration;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpMethod;
import io.vertx.rxjava3.core.http.HttpClient;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

@GatewayTest
public class JsonToToonPolicyHttpProxyApiIntegrationTest extends AbstractPolicyTest<JsonToToonPolicy, JsonToToonPolicyConfiguration> {

    @Override
    public void configureEntrypoints(Map<String, EntrypointConnectorPlugin<?, ?>> entrypoints) {
        entrypoints.putIfAbsent("http-proxy", EntrypointBuilder.build("http-proxy", HttpProxyEntrypointConnectorFactory.class));
    }

    @Override
    public void configureEndpoints(Map<String, EndpointConnectorPlugin<?, ?>> endpoints) {
        endpoints.putIfAbsent("http-proxy", EndpointBuilder.build("http-proxy", (Class) HttpProxyEndpointConnectorFactory.class));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-options.json" })
    void should_convert_with_options(HttpClient httpClient) throws Exception {
        var json = """
            {
              "user": {
                "id": 123,
                "name": "Ada",
                "tags": ["reading", "gaming"]
              }
            }""";
        // With PIPE delimiter option configured in the API definition
        var toonWithPipe = """
            user:
              id: 123
              name: Ada
              tags[2|]: reading|gaming""";

        wiremock.stubFor(post("/endpoint").willReturn(ok().withBody(toonWithPipe)));

        httpClient
            .rxRequest(HttpMethod.POST, "/http-proxy-api-options")
            .flatMap(request -> request.rxSend(Buffer.buffer(json)))
            .flatMap(response -> {
                assertThat(response.statusCode()).isEqualTo(HttpStatusCode.OK_200);
                assertThat(response.headers().get("Content-Type")).isEqualTo("application/json");
                return response.body();
            })
            .test()
            .awaitCount(1)
            .assertValue(buffer -> {
                assertThat(buffer.toString()).isEqualTo("{\"user\":{\"id\":123,\"name\":\"Ada\",\"tags\":[\"reading\",\"gaming\"]}}");
                return true;
            })
            .assertNoErrors();

        wiremock.verify(
            1,
            postRequestedFor(urlPathEqualTo("/endpoint"))
                .withRequestBody(equalTo(toonWithPipe))
                .withHeader("Content-Type", equalTo("text/toon"))
        );
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api.json" })
    void should_convert_json_to_toon_and_back_to_json(HttpClient httpClient) throws Exception {
        var json = "{\"hello\":\"world\"}";
        var toon = JToon.encodeJson(json);

        wiremock.stubFor(post("/endpoint").willReturn(ok().withBody(toon)));

        httpClient
            .rxRequest(HttpMethod.POST, "/http-proxy-api")
            .flatMap(request -> request.rxSend(Buffer.buffer(json)))
            .flatMap(response -> {
                assertThat(response.statusCode()).isEqualTo(HttpStatusCode.OK_200);
                assertThat(response.headers().get("Content-Type")).isEqualTo("application/json");
                return response.body();
            })
            .test()
            .awaitCount(1)
            .assertValue(buffer -> {
                assertThat(buffer.toString()).isEqualTo(json);
                return true;
            })
            .assertNoErrors();

        wiremock.verify(1, postRequestedFor(urlPathEqualTo("/endpoint")).withRequestBody(equalTo(toon)));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-pretty.json" })
    void should_convert_toon_to_pretty_json(HttpClient httpClient) throws Exception {
        var toon = "hello: world";
        // We look for a multiline JSON output (indicating pretty print)
        // Default ObjectMapper pretty printer uses standard indentation

        wiremock.stubFor(post("/endpoint").willReturn(ok().withBody(toon)));

        httpClient
            .rxRequest(HttpMethod.POST, "/http-proxy-api-pretty")
            .flatMap(request -> request.rxSend(Buffer.buffer(toon)))
            .flatMap(response -> {
                assertThat(response.statusCode()).isEqualTo(HttpStatusCode.OK_200);
                return response.body();
            })
            .test()
            .awaitCount(1)
            .assertValue(buffer -> {
                String json = buffer.toString();
                assertThat(json).isEqualTo(
                    """
                    {
                      "hello" : "world"
                    }"""
                );
                return true;
            })
            .assertNoErrors();

        wiremock.verify(1, postRequestedFor(urlPathEqualTo("/endpoint")).withRequestBody(equalTo(toon)));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api.json" })
    void should_return_500_when_invalid_json_on_request(HttpClient httpClient) throws Exception {
        var invalidJson = "{\"hello\": \"world\""; // Missing closing brace

        httpClient
            .rxRequest(HttpMethod.POST, "/http-proxy-api")
            .flatMap(request -> request.rxSend(Buffer.buffer(invalidJson)))
            .test()
            .awaitCount(1)
            .assertValue(response -> {
                assertThat(response.statusCode()).isEqualTo(HttpStatusCode.INTERNAL_SERVER_ERROR_500);
                return true;
            })
            .assertNoErrors();

        // Verify that the request never reached the backend
        wiremock.verify(0, postRequestedFor(urlPathEqualTo("/endpoint")));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-length-marker.json" })
    void should_ignore_deprecated_length_marker(HttpClient httpClient) throws Exception {
        wiremock.stubFor(post("/endpoint").willReturn(ok().withBody("hello: world")));

        httpClient
            .rxRequest(HttpMethod.POST, "/http-proxy-api-length-marker")
            .flatMap(request -> request.rxSend(Buffer.buffer("{\"tags\":[\"a\",\"b\"]}")))
            .test()
            .awaitCount(1)
            .assertValue(response -> {
                assertThat(response.statusCode()).as("response status").isEqualTo(HttpStatusCode.OK_200);
                return true;
            })
            .assertNoErrors();

        wiremock.verify(1, postRequestedFor(urlPathEqualTo("/endpoint")).withRequestBody(equalTo("tags[2]: a,b")));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api.json" })
    void should_return_500_when_toon_response_uses_length_marker_in_strict_mode(HttpClient httpClient) {
        assertToonResponseRejected(httpClient, "/http-proxy-api", "tags[#2]: a,b");
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-lenient.json" })
    void should_return_500_when_toon_response_uses_length_marker_in_lenient_mode(HttpClient httpClient) {
        // jtoon 3 refuses the [#N] header whatever strict is set to, so a 1.x backend gets an error, never a
        // silently different JSON shape
        assertToonResponseRejected(httpClient, "/http-proxy-api-lenient", "tags[#2]: a,b");
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api.json" })
    void should_convert_toon_response_at_default_max_nesting_depth(HttpClient httpClient) {
        assertToonResponseConverted(httpClient, "/http-proxy-api", nestedToon(256));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api.json" })
    void should_return_500_when_toon_response_exceeds_default_max_nesting_depth(HttpClient httpClient) {
        assertToonResponseRejected(httpClient, "/http-proxy-api", nestedToon(257));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-max-depth.json" })
    void should_convert_toon_response_at_configured_max_nesting_depth(HttpClient httpClient) {
        assertToonResponseConverted(httpClient, "/http-proxy-api-max-depth", nestedToon(10));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-max-depth.json" })
    void should_return_500_when_toon_response_exceeds_configured_max_nesting_depth(HttpClient httpClient) {
        assertToonResponseRejected(httpClient, "/http-proxy-api-max-depth", nestedToon(11));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-max-depth.json" })
    void should_convert_toon_response_with_dotted_keys_at_configured_max_nesting_depth(HttpClient httpClient) {
        assertToonResponseConverted(httpClient, "/http-proxy-api-max-depth", dottedToon(10));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-max-depth.json" })
    void should_return_500_when_toon_response_with_dotted_keys_exceeds_configured_max_nesting_depth(HttpClient httpClient) {
        assertToonResponseRejected(httpClient, "/http-proxy-api-max-depth", dottedToon(11));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-max-depth.json" })
    void should_return_500_when_indentation_and_dotted_keys_together_exceed_configured_max_nesting_depth(HttpClient httpClient) {
        // 5 levels of indentation, then 6 more levels from the dotted key
        var toon = nestedToon(5) + "  ".repeat(5) + "a.b.c.d.e.f.g: 1\n";

        assertToonResponseRejected(httpClient, "/http-proxy-api-max-depth", toon);
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-indent.json" })
    void should_convert_toon_response_at_configured_max_nesting_depth_with_indent_4(HttpClient httpClient) {
        assertToonResponseConverted(httpClient, "/http-proxy-api-indent", nestedToon(10, 4));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-indent.json" })
    void should_return_500_when_toon_response_exceeds_configured_max_nesting_depth_with_indent_4(HttpClient httpClient) {
        assertToonResponseRejected(httpClient, "/http-proxy-api-indent", nestedToon(11, 4));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-max-depth.json" })
    void should_convert_toon_response_with_whitespace_only_lines_deeper_than_max_nesting_depth(HttpClient httpClient) {
        var deepWhitespace = "  ".repeat(20);
        var toon = "first:\n  value: 1\n" + deepWhitespace + "\nsecond: 2\n" + deepWhitespace + "\n";

        assertToonResponseConverted(httpClient, "/http-proxy-api-max-depth", toon);
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-max-depth.json" })
    void should_return_500_when_toon_response_has_a_tab_in_indentation(HttpClient httpClient) {
        // strict mode (the default) rejects tabs in indentation, whatever the depth they would hide
        var toon = "key:\n  \t" + "  ".repeat(20) + "value: 1\n";

        assertToonResponseRejected(httpClient, "/http-proxy-api-max-depth", toon);
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-max-depth.json" })
    void should_convert_toon_response_with_an_array_at_the_configured_max_nesting_depth(HttpClient httpClient) {
        assertToonResponseConverted(httpClient, "/http-proxy-api-max-depth", nestedToonWithArray(9));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-max-depth.json" })
    void should_return_500_when_an_array_is_nested_past_the_configured_max_nesting_depth(HttpClient httpClient) {
        assertToonResponseRejected(httpClient, "/http-proxy-api-max-depth", nestedToonWithArray(10));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api.json" })
    void should_convert_toon_response_with_nested_list_items_at_the_default_max_nesting_depth(HttpClient httpClient) {
        // list items recurse in the decoder without being counted by jtoon's own limit, so the deepest shape the
        // default limit accepts has to decode and serialize without exhausting the stack
        assertToonResponseConverted(httpClient, "/http-proxy-api", nestedListToon(256));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api.json" })
    void should_convert_toon_response_with_nested_keyed_list_items_at_the_default_max_nesting_depth(HttpClient httpClient) {
        // keyed list items spend two indentation levels per nesting level, so 128 of them is what the default
        // limit of 256 allows
        assertToonResponseConverted(httpClient, "/http-proxy-api", nestedKeyedListToon(128));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-max-depth.json" })
    void should_convert_toon_response_with_nested_list_items_at_the_configured_max_nesting_depth(HttpClient httpClient) {
        assertToonResponseConverted(httpClient, "/http-proxy-api-max-depth", nestedListToon(10));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-max-depth.json" })
    void should_return_500_when_nested_list_items_exceed_the_configured_max_nesting_depth(HttpClient httpClient) {
        assertToonResponseRejected(httpClient, "/http-proxy-api-max-depth", nestedListToon(11));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-encode-depth.json" })
    void should_convert_json_request_at_the_configured_max_nesting_depth(HttpClient httpClient) {
        wiremock.stubFor(post("/endpoint").willReturn(ok().withBody("hello: world")));

        httpClient
            .rxRequest(HttpMethod.POST, "/http-proxy-api-encode-depth")
            .flatMap(request -> request.rxSend(Buffer.buffer(nestedJson(10))))
            .test()
            .awaitDone(30, TimeUnit.SECONDS)
            .assertValue(response -> {
                assertThat(response.statusCode()).as("response status").isEqualTo(HttpStatusCode.OK_200);
                return true;
            })
            .assertNoErrors();

        wiremock.verify(1, postRequestedFor(urlPathEqualTo("/endpoint")));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-encode-depth.json" })
    void should_return_500_when_json_request_exceeds_the_configured_max_nesting_depth(HttpClient httpClient) {
        assertJsonRequestRejected(httpClient, nestedJson(11));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-encode-depth.json" })
    void should_not_count_braces_inside_strings_when_bounding_json_depth(HttpClient httpClient) {
        wiremock.stubFor(post("/endpoint").willReturn(ok().withBody("hello: world")));

        // the braces and brackets live in a string value and in a key, so the document is two levels deep
        var json = "{\"a{[\":{\"b\":\"{{{{[[[[ \\\" {{{{\"}}";

        httpClient
            .rxRequest(HttpMethod.POST, "/http-proxy-api-encode-depth")
            .flatMap(request -> request.rxSend(Buffer.buffer(json)))
            .test()
            .awaitDone(30, TimeUnit.SECONDS)
            .assertValue(response -> {
                assertThat(response.statusCode()).as("response status").isEqualTo(HttpStatusCode.OK_200);
                return true;
            })
            .assertNoErrors();

        wiremock.verify(1, postRequestedFor(urlPathEqualTo("/endpoint")));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-encode-depth.json" })
    void should_return_500_when_json_request_nests_arrays_past_the_configured_max_nesting_depth(HttpClient httpClient) {
        // 12 brackets put the deepest array at level 11, one past the configured limit of 10
        assertJsonRequestRejected(httpClient, "[".repeat(12) + "1" + "]".repeat(12));
    }

    private void assertJsonRequestRejected(HttpClient httpClient, String json) {
        httpClient
            .rxRequest(HttpMethod.POST, "/http-proxy-api-encode-depth")
            .flatMap(request -> request.rxSend(Buffer.buffer(json)))
            .flatMap(response -> {
                assertThat(response.statusCode()).as("response status").isEqualTo(HttpStatusCode.INTERNAL_SERVER_ERROR_500);
                return response.body();
            })
            .test()
            .awaitDone(30, TimeUnit.SECONDS)
            .assertValue(body -> {
                assertThat(body.toString()).as("response body").contains("Unable to perform conversion");
                return true;
            })
            .assertNoErrors();

        wiremock.verify(0, postRequestedFor(urlPathEqualTo("/endpoint")));
    }

    private void assertToonResponseConverted(HttpClient httpClient, String path, String toon) {
        wiremock.stubFor(post("/endpoint").willReturn(ok().withBody(toon)));

        httpClient
            .rxRequest(HttpMethod.POST, path)
            .flatMap(request -> request.rxSend(Buffer.buffer("{\"hello\":\"world\"}")))
            .test()
            .awaitDone(30, TimeUnit.SECONDS)
            .assertValue(response -> {
                assertThat(response.statusCode()).as("response status").isEqualTo(HttpStatusCode.OK_200);
                return true;
            })
            .assertNoErrors();
    }

    private void assertToonResponseRejected(HttpClient httpClient, String path, String toon) {
        wiremock.stubFor(post("/endpoint").willReturn(ok().withBody(toon)));

        httpClient
            .rxRequest(HttpMethod.POST, path)
            .flatMap(request -> request.rxSend(Buffer.buffer("{\"hello\":\"world\"}")))
            .flatMap(response -> {
                assertThat(response.statusCode()).as("response status").isEqualTo(HttpStatusCode.INTERNAL_SERVER_ERROR_500);
                return response.body();
            })
            .test()
            .awaitDone(30, TimeUnit.SECONDS)
            .assertValue(body -> {
                assertThat(body.toString()).as("response body").contains("Unable to perform conversion");
                return true;
            })
            .assertNoErrors();
    }

    /**
     * Builds a TOON document whose deepest line is indented by {@code depth} levels.
     */
    private static String nestedToon(int depth) {
        return nestedToon(depth, 2);
    }

    /**
     * Builds a TOON document whose deepest line is indented by {@code depth} levels of {@code indent} spaces.
     */
    private static String nestedToon(int depth, int indent) {
        var toon = new StringBuilder();
        for (int level = 0; level < depth; level++) {
            toon.append(" ".repeat(level * indent)).append("key:\n");
        }
        return toon.append(" ".repeat(depth * indent)).append("value: 1\n").toString();
    }

    /**
     * Builds a JSON document of {@code depth + 1} nested objects, so the deepest one sits at level {@code depth}
     * like the deepest object of {@link #nestedToon(int)}.
     */
    private static String nestedJson(int depth) {
        return "{\"key\":".repeat(depth) + "{\"value\":1}" + "}".repeat(depth);
    }

    /**
     * Builds a single unindented TOON line whose dotted key expands into {@code depth} nested objects below the root,
     * the same nesting as {@link #nestedToon(int)}.
     */
    private static String dottedToon(int depth) {
        return "key.".repeat(depth) + "value: 1\n";
    }

    /**
     * Builds a TOON document indented by {@code depth} levels whose deepest line holds an inline array, so the
     * array sits one decoded level below the deepest object: {@code depth + 1}.
     */
    private static String nestedToonWithArray(int depth) {
        var toon = new StringBuilder();
        for (int level = 0; level < depth; level++) {
            toon.append("  ".repeat(level)).append("key:\n");
        }
        return toon.append("  ".repeat(depth)).append("items[2]: a,b\n").toString();
    }

    /**
     * Builds a TOON document of {@code depth} nested single-item lists, so the deepest array sits both at
     * indentation level {@code depth} and at decoded level {@code depth}.
     */
    private static String nestedListToon(int depth) {
        var toon = new StringBuilder("a[1]:\n");
        for (int level = 1; level < depth; level++) {
            toon.append("  ".repeat(level)).append("- [1]:\n");
        }
        return toon.append("  ".repeat(depth)).append("- 1\n").toString();
    }

    /**
     * Builds a TOON document of {@code depth} nested single-item lists of objects, the shape that costs the most
     * per level: a keyed list item sits two indentation levels below the previous one, so the deepest line is at
     * indentation level {@code 2 * depth - 1}, and the decoded value is as deep.
     */
    private static String nestedKeyedListToon(int depth) {
        var toon = new StringBuilder("a[1]:\n");
        for (int level = 1; level < depth; level++) {
            toon.append("  ".repeat(2 * level - 1)).append("- b[1]:\n");
        }
        return toon.append("  ".repeat(2 * depth - 1)).append("- 1\n").toString();
    }
}
