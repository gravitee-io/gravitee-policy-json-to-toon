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
import io.vertx.core.http.HttpMethod;
import io.vertx.rxjava3.core.buffer.Buffer;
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
    void should_prefix_array_length_with_marker(HttpClient httpClient) throws Exception {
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

        wiremock.verify(1, postRequestedFor(urlPathEqualTo("/endpoint")).withRequestBody(equalTo("tags[#2]: a,b")));
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api.json" })
    void should_convert_toon_response_at_default_max_nesting_depth(HttpClient httpClient) throws Exception {
        wiremock.stubFor(post("/endpoint").willReturn(ok().withBody(nestedToon(256))));

        httpClient
            .rxRequest(HttpMethod.POST, "/http-proxy-api")
            .flatMap(request -> request.rxSend(Buffer.buffer("{\"hello\":\"world\"}")))
            .test()
            .awaitDone(30, TimeUnit.SECONDS)
            .assertValue(response -> {
                assertThat(response.statusCode()).as("response status").isEqualTo(HttpStatusCode.OK_200);
                return true;
            })
            .assertNoErrors();
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api.json" })
    void should_return_500_when_toon_response_exceeds_default_max_nesting_depth(HttpClient httpClient) throws Exception {
        wiremock.stubFor(post("/endpoint").willReturn(ok().withBody(nestedToon(257))));

        httpClient
            .rxRequest(HttpMethod.POST, "/http-proxy-api")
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

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-max-depth.json" })
    void should_convert_toon_response_at_configured_max_nesting_depth(HttpClient httpClient) throws Exception {
        wiremock.stubFor(post("/endpoint").willReturn(ok().withBody(nestedToon(10))));

        httpClient
            .rxRequest(HttpMethod.POST, "/http-proxy-api-max-depth")
            .flatMap(request -> request.rxSend(Buffer.buffer("{\"hello\":\"world\"}")))
            .test()
            .awaitDone(30, TimeUnit.SECONDS)
            .assertValue(response -> {
                assertThat(response.statusCode()).as("response status").isEqualTo(HttpStatusCode.OK_200);
                return true;
            })
            .assertNoErrors();
    }

    @Test
    @DeployApi({ "/apis/v4/http-proxy-api-max-depth.json" })
    void should_return_500_when_toon_response_exceeds_configured_max_nesting_depth(HttpClient httpClient) throws Exception {
        wiremock.stubFor(post("/endpoint").willReturn(ok().withBody(nestedToon(11))));

        httpClient
            .rxRequest(HttpMethod.POST, "/http-proxy-api-max-depth")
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
        var toon = new StringBuilder();
        for (int level = 0; level < depth; level++) {
            toon.append("  ".repeat(level)).append("key:\n");
        }
        return toon.append("  ".repeat(depth)).append("value: 1\n").toString();
    }
}
