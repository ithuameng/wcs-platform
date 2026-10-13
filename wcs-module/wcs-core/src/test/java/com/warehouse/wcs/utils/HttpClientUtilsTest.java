package com.warehouse.wcs.utils;

import com.warehouse.wcs.exception.ServiceException;
import org.apache.http.HttpEntity;
import org.apache.http.HttpHost;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * {@link HttpClientUtils} 单测。使用 mockito-inline 拦截静态工厂
 * {@code HttpClients.createDefault()/custom()}，验证成功路径返回响应体、
 * 以及底层 IOException 被正确翻译为业务异常 {@link ServiceException}。
 */
class HttpClientUtilsTest {

    @Test
    void sendPost_withHostPort_returnsBodyOnSuccess() throws Exception {
        try (MockedStatic<HttpClients> mocked = mockStatic(HttpClients.class)) {
            CloseableHttpClient client = mock(CloseableHttpClient.class);
            mocked.when(HttpClients::createDefault).thenReturn(client);
            CloseableHttpResponse resp = mock(CloseableHttpResponse.class);
            when(client.execute(any(HttpHost.class), any(HttpPost.class))).thenReturn(resp);
            HttpEntity entity = new StringEntity("OK", ContentType.TEXT_PLAIN);
            when(resp.getEntity()).thenReturn(entity);

            String r = HttpClientUtils.sendPost("h", 80, "/u", "req", 1000);
            assertThat(r).isEqualTo("OK");
        }
    }

    @Test
    void sendPost_withHostPort_translatesIoExceptionToServiceException() throws Exception {
        try (MockedStatic<HttpClients> mocked = mockStatic(HttpClients.class)) {
            CloseableHttpClient client = mock(CloseableHttpClient.class);
            mocked.when(HttpClients::createDefault).thenReturn(client);
            when(client.execute(any(HttpHost.class), any(HttpPost.class))).thenThrow(new IOException("boom"));

            assertThatThrownBy(() -> HttpClientUtils.sendPost("h", 80, "/u", "req", 1000))
                    .isInstanceOf(ServiceException.class)
                    .hasMessageContaining("boom");
        }
    }

    @Test
    void sendPost_withUrlOnly_returnsBodyOnSuccess() throws Exception {
        try (MockedStatic<HttpClients> mocked = mockStatic(HttpClients.class)) {
            CloseableHttpClient client = mock(CloseableHttpClient.class);
            mocked.when(HttpClients::createDefault).thenReturn(client);
            CloseableHttpResponse resp = mock(CloseableHttpResponse.class);
            when(client.execute(any(HttpPost.class))).thenReturn(resp);
            when(resp.getEntity()).thenReturn(new StringEntity("OK2", ContentType.TEXT_PLAIN));

            String r = HttpClientUtils.sendPost("http://h:80/u", "req", 1000);
            assertThat(r).isEqualTo("OK2");
        }
    }

    @Test
    void sendGet_returnsBodyOnSuccess() throws Exception {
        try (MockedStatic<HttpClients> mocked = mockStatic(HttpClients.class)) {
            CloseableHttpClient client = mock(CloseableHttpClient.class);
            mocked.when(HttpClients::createDefault).thenReturn(client);
            CloseableHttpResponse resp = mock(CloseableHttpResponse.class);
            when(client.execute(any(HttpGet.class))).thenReturn(resp);
            when(resp.getEntity()).thenReturn(new StringEntity("GET_OK", ContentType.TEXT_PLAIN));

            String r = HttpClientUtils.sendGet("h", 80, "/p", "B1", 1000);
            assertThat(r).isEqualTo("GET_OK");
        }
    }

    @Test
    void sendPostWithBasicAuth_returnsBodyOnSuccess() throws Exception {
        try (MockedStatic<HttpClients> mocked = mockStatic(HttpClients.class)) {
            org.apache.http.impl.client.HttpClientBuilder builder = mock(org.apache.http.impl.client.HttpClientBuilder.class);
            mocked.when(HttpClients::custom).thenReturn(builder);
            CloseableHttpClient client = mock(CloseableHttpClient.class);
            when(builder.setDefaultCredentialsProvider(any())).thenReturn(builder);
            when(builder.build()).thenReturn(client);
            CloseableHttpResponse resp = mock(CloseableHttpResponse.class);
            when(client.execute(any(HttpHost.class), any(HttpPost.class))).thenReturn(resp);
            when(resp.getEntity()).thenReturn(new StringEntity("AUTH_OK", ContentType.TEXT_PLAIN));

            String r = HttpClientUtils.sendPostWithBasicAuth("h", 80, "/u", "req", "u", "p", 1000);
            assertThat(r).isEqualTo("AUTH_OK");
        }
    }
}
