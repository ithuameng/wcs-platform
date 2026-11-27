package com.warehouse.wcs.utils;

import com.warehouse.wcs.exception.ServiceException;
import org.apache.http.conn.ConnectTimeoutException;
import org.apache.http.HttpEntity;
import org.apache.http.HttpHost;
import org.apache.http.auth.AuthScope;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.apache.http.client.CredentialsProvider;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.BasicCredentialsProvider;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.Map;

/**
 * @author qq115
 */
public class HttpClientUtils {
    private static final Logger logger = LoggerFactory.getLogger(HttpClientUtils.class);

    /**
     * <使用host-port-url-httpClient发送post请求>
     * @param host
     * @param port
     * @param url
     * @param request
     * @param timeout
     * @return String
     * @author wangrui
     * @date 2024/7/16 14:38
     */
    public static String sendPost(String host, int port, String url, String request, int timeout) {
        return sendPost(host, port, url, request, timeout, null, null);
    }

    /**
     * 带自定义请求头与 Content-Type 的 POST（供 RCS 实例扩展配置使用）。
     *
     * @param headers     额外请求头，可为空；同名默认头会被覆盖（Content-Type 请走 contentType 参数）
     * @param contentType 出站 Content-Type，可为空（默认 application/json;charset=UTF-8）；
     *                    不含 charset 时自动补 UTF-8
     */
    public static String sendPost(String host, int port, String url, String request, int timeout,
                                  Map<String, String> headers, String contentType) {
        String response = null;
        CloseableHttpClient httpClient = null;
        CloseableHttpResponse httpResponse = null;
        try {
            httpClient = HttpClients.createDefault();
            //超时设置：Request不会继承客户端级别的请求配置，所以在自定义Request的时候，需要将客户端的默认配置拷贝过去
            //setConnectTimeout:连接超时时间，单位为毫秒
            //setConnectionRequestTimeout:获取连接池连接超时
            //setSocketTimeout:Socket读数据的超时时间，即从服务器获取响应数据需要等待的时间
            RequestConfig requestConfig = RequestConfig.custom().setConnectTimeout(timeout).setConnectionRequestTimeout(timeout).setSocketTimeout(timeout).build();
            //创建一个目标主机对象
            HttpHost httpHost = new HttpHost(host, port, "http");
            HttpPost httppost = new HttpPost(url);
            httppost.setConfig(requestConfig);
            StringEntity stringentity = new StringEntity(request, resolveContentType(contentType));
            httppost.setEntity(stringentity);
            if (headers != null) {
                for (Map.Entry<String, String> h : headers.entrySet()) {
                    if (h.getKey() == null || h.getValue() == null
                            || "content-type".equalsIgnoreCase(h.getKey().trim())) {
                        continue;
                    }
                    httppost.setHeader(h.getKey().trim(), h.getValue());
                }
            }
            httpResponse = httpClient.execute(httpHost,httppost);
            //7. 转换成实体类
            HttpEntity entity = httpResponse.getEntity();
            if (null != entity) {
                response = EntityUtils.toString(entity, "UTF-8");
            }
        } catch (SocketTimeoutException | ConnectTimeoutException e) {
            //SocketTimeoutException：是Java包下抛出的异常，这定义了Socket读数据的超时时间，即从server获取响应数据须要等待的时间；当读取或者接收Socket超时会抛出SocketTimeoutException
            logger.error("HTTP POST外部请求连接失败 SocketTimeoutException, host=" + host + ",port=" + port + ",url=" + url + ",param=" + request);
            throw new ServiceException("HTTP POST外部请求连接失败 SocketTimeoutException：" + e.getMessage());
        } catch (IOException e) {
            logger.error("HTTP POST外部请求连接失败 IOException, host=" + host + ",port=" + port + ",url=" + url + ",param=" + request);
            throw new ServiceException("HTTP POST外部请求连接失败 IOException：" + e.getMessage());
        } catch (Exception e){
            logger.error("HTTP POST外部请求连接失败 Exception, host=" + host + ",port=" + port + ",url=" + url + ",param=" + request);
            throw new ServiceException("HTTP POST外部请求连接失败 Exception：" + e.getMessage());
        } finally {
            if (httpClient != null) {
                try {
                    httpClient.close();
                } catch (IOException e) {
                    logger.error("关闭 HttpClient 失败", e);
                }
            }
            if (httpResponse != null) {
                try {
                    httpResponse.close();
                } catch (IOException e) {
                    logger.error("关闭 HttpResponse 失败", e);
                }
            }
        }
        return response;
    }

    /**
     * <使用host-port-url-httpClient发送Basic认证post请求>
     * @param host
     * @param port
     * @param url
     * @param request
     * @param username
     * @param password
     * @param timeout
     * @return String
     * @author wangrui
     * @date 2024/7/23 16:43
     */
    public static String sendPostWithBasicAuth(String host, int port, String url, String request, String username, String password, int timeout) {
        String response = null;
        CloseableHttpClient httpClient = null;
        CloseableHttpResponse httpResponse = null;
        try {
            CredentialsProvider credentialsProvider = new BasicCredentialsProvider();
            credentialsProvider.setCredentials(new AuthScope(host, port),
                    new UsernamePasswordCredentials(username, password));

            httpClient = HttpClients.custom().setDefaultCredentialsProvider(credentialsProvider).build();
            RequestConfig requestConfig = RequestConfig.custom().setConnectTimeout(timeout).setConnectionRequestTimeout(timeout).setSocketTimeout(timeout).build();

            HttpHost httpHost = new HttpHost(host, port, "http");
            HttpPost httppost = new HttpPost(url);
            httppost.setConfig(requestConfig);
            StringEntity stringentity = new StringEntity(request,
                    ContentType.create("application/json", "UTF-8"));
            httppost.setEntity(stringentity);
            httpResponse = httpClient.execute(httpHost, httppost);

            HttpEntity entity = httpResponse.getEntity();
            if (entity != null) {
                response = EntityUtils.toString(entity, "UTF-8");
            }
        } catch (SocketTimeoutException | ConnectTimeoutException e) {
            logger.error("HTTP POST外部请求连接失败 SocketTimeoutException, host=" + host + ",port=" + port + ",url=" + url + ",param=" + request);
            throw new ServiceException("HTTP POST外部请求连接失败 SocketTimeoutException：" + e.getMessage());
        } catch (IOException e) {
            logger.error("HTTP POST外部请求连接失败 IOException, host=" + host + ",port=" + port + ",url=" + url + ",param=" + request);
            throw new ServiceException("HTTP POST外部请求连接失败 IOException：" + e.getMessage());
        } catch (Exception e) {
            logger.error("HTTP POST外部请求连接失败 Exception, host=" + host + ",port=" + port + ",url=" + url + ",param=" + request);
            throw new ServiceException("HTTP POST外部请求连接失败 Exception：" + e.getMessage());
        } finally {
            if (httpClient != null) {
                try {
                    httpClient.close();
                } catch (IOException e) {
                    logger.error("关闭 HttpClient 失败", e);
                }
            }
            if (httpResponse != null) {
                try {
                    httpResponse.close();
                } catch (IOException e) {
                    logger.error("关闭 HttpResponse 失败", e);
                }
            }
        }
        return response;
    }

    /**
     * <httpClient发送get请求>
     * @param host
     * @param port
     * @param url
     * @param request
     * @param timeout
     * @return String
     * @author wangrui
     * @date 2024/7/16 14:39
     */
    public static String sendGet(String host, int port, String url, String request, int timeout) {
        String response = null;
        CloseableHttpClient httpClient = null;
        CloseableHttpResponse httpResponse = null;
        try {
            httpClient = HttpClients.createDefault();
            //超时设置
            RequestConfig requestConfig = RequestConfig.custom().setConnectTimeout(timeout).setConnectionRequestTimeout(timeout).setSocketTimeout(timeout).build();
            String fullUrl = "http://" + host + ":" + port + url + "&batchNumber=" + request; //拼接参数到URL
            HttpGet httpGet = new HttpGet(fullUrl);
            httpGet.setConfig(requestConfig);
            httpResponse = httpClient.execute(httpGet);
            //转换成实体类
            HttpEntity entity = httpResponse.getEntity();
            if (null != entity) {
                response = EntityUtils.toString(entity, "UTF-8");
            }
        } catch (SocketTimeoutException | ConnectTimeoutException e) {
            //SocketTimeoutException：是Java包下抛出的异常，这定义了Socket读数据的超时时间，即从server获取响应数据须要等待的时间；当读取或者接收Socket超时会抛出SocketTimeoutException
            logger.error("HTTP GET外部请求连接失败 SocketTimeoutException, host=" + host + ",port=" + port + ",url=" + url + ",param=" + request);
            throw new ServiceException("HTTP GET外部请求连接失败 SocketTimeoutException：" + e.getMessage());
        } catch (IOException e) {
            logger.error("HTTP GET外部请求连接失败 IOException, host=" + host + ",port=" + port + ",url=" + url + ",param=" + request);
            throw new ServiceException("HTTP GET外部请求连接失败 IOException：" + e.getMessage());
        } catch (Exception e){
            logger.error("HTTP GET外部请求连接失败 Exception, host=" + host + ",port=" + port + ",url=" + url + ",param=" + request);
            throw new ServiceException("HTTP GET外部请求连接失败：" + e.getMessage());
        } finally {
            if (httpClient != null) {
                try {
                    httpClient.close();
                } catch (IOException e) {
                    logger.error("关闭 HttpClient 失败", e);
                }
            }
            if (httpResponse != null) {
                try {
                    httpResponse.close();
                } catch (IOException e) {
                    logger.error("关闭 HttpResponse 失败", e);
                }
            }
        }
        return response;
    }

    /**
     * <使用url-httpClient发送post请求>
     * @param url
     * @param request
     * @param timeout
     * @return String
     * @author wangrui
     * @date 2024/7/16 14:39
     */
    public static String sendPost(String url, String request, int timeout) {
        String response = null;
        CloseableHttpClient httpClient = null;
        CloseableHttpResponse httpResponse = null;
        try {
            httpClient = HttpClients.createDefault();
            //超时设置：Request不会继承客户端级别的请求配置，所以在自定义Request的时候，需要将客户端的默认配置拷贝过去
            //setConnectTimeout:连接超时时间，单位为毫秒
            //setConnectionRequestTimeout:获取连接池连接超时
            //setSocketTimeout:Socket读数据的超时时间，即从服务器获取响应数据需要等待的时间
            RequestConfig requestConfig = RequestConfig.custom().setConnectTimeout(timeout).setConnectionRequestTimeout(timeout).setSocketTimeout(timeout).build();
            //创建一个目标主机对象
            HttpPost httppost = new HttpPost(url);

            httppost.setConfig(requestConfig);
            StringEntity stringentity = new StringEntity(request,
                    ContentType.create("application/json", "UTF-8"));
            httppost.setEntity(stringentity);
            httpResponse = httpClient.execute(httppost);
            //7. 转换成实体类
            HttpEntity entity = httpResponse.getEntity();
            if (null != entity) {
                response = EntityUtils.toString(entity, "UTF-8");
            }
        } catch (SocketTimeoutException | ConnectTimeoutException e) {
            //SocketTimeoutException：是Java包下抛出的异常，这定义了Socket读数据的超时时间，即从server获取响应数据须要等待的时间；当读取或者接收Socket超时会抛出SocketTimeoutException
            logger.error("HTTP POST外部请求连接失败 SocketTimeoutException, url=" + url + ",param=" + request);
            throw new ServiceException("HTTP POST外部请求连接失败 SocketTimeoutException：" + e.getMessage());
        } catch (IOException e) {
            logger.error("HTTP POST外部请求连接失败 IOException, url=" + url + ",param=" + request);
            throw new ServiceException("HTTP POST外部请求连接失败 IOException：" + e.getMessage());
        } catch (Exception e){
            logger.error("HTTP POST外部请求连接失败 Exception, url=" + url + ",param=" + request);
            throw new ServiceException("HTTP POST外部请求连接失败 Exception：" + e.getMessage());
        } finally {
            if (httpClient != null) {
                try {
                    httpClient.close();
                } catch (IOException e) {
                    logger.error("关闭 HttpClient 失败", e);
                }
            }
            if (httpResponse != null) {
                try {
                    httpResponse.close();
                } catch (IOException e) {
                    logger.error("关闭 HttpResponse 失败", e);
                }
            }
        }
        return response;
    }

    /** 解析出站 Content-Type：空=application/json;charset=UTF-8；不含 charset 时自动补 UTF-8 */
    private static ContentType resolveContentType(String contentType) {
        if (contentType == null || contentType.trim().isEmpty()) {
            return ContentType.create("application/json", "UTF-8");
        }
        String ct = contentType.trim();
        if (ct.toLowerCase().contains("charset")) {
            return ContentType.parse(ct);
        }
        return ContentType.create(ct, "UTF-8");
    }

}
