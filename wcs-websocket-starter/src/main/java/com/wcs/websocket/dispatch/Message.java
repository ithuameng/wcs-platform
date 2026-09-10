package com.wcs.websocket.dispatch;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * WebSocket 消息协议实体
 *
 * 客户端 → 服务端：
 *   {"action":"sub",   "seq":"1", "data":{"topic":"plc:rfid"}}
 *   {"action":"unsub", "seq":"2", "data":{"topic":"plc:rfid"}}
 *   {"action":"ping",  "seq":"3"}
 *
 * 服务端 → 客户端：
 *   {"action":"res",   "seq":"1", "code":0,  "data":"ok"}
 *   {"action":"push",  "seq":null,"topic":"plc:rfid","type":"UPDATE","data":{...}}
 *   {"action":"pong",  "seq":"3", "code":0}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Message {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /** 动作：sub / unsub / ping / pong / push / res */
    private String action;

    /** 请求序列号（请求必填，推送为 null） */
    private String seq;

    /** 响应码（res 消息）：0=成功，>0=错误 */
    private Integer code;

    /** 消息体 */
    private Object data;

    /** 主题（push 消息专用） */
    private String topic;

    /** 变更类型（push 消息专用）：UPDATE / DELETE / FULL */
    private String type;

    public Message() {}

    /** 构建请求消息 */
    public Message(String action, String seq, Object data) {
        this.action = action;
        this.seq = seq;
        this.data = data;
    }

    /** 构建响应消息 */
    public Message(String action, String seq, int code, Object data) {
        this.action = action;
        this.seq = seq;
        this.code = code;
        this.data = data;
    }

    /** 构建推送消息 */
    public static Message push(String topic, String type, Object data) {
        Message msg = new Message();
        msg.action = "push";
        msg.topic = topic;
        msg.type = type;
        msg.data = data;
        return msg;
    }

    /** 序列化为 JSON */
    public String toJson() {
        return toJson(this);
    }

    /** 静态序列化 */
    public static String toJson(Message msg) {
        try {
            return OBJECT_MAPPER.writeValueAsString(msg);
        } catch (JsonProcessingException e) {
            return "{\"action\":\"res\",\"code\":500,\"data\":\"serialize error\"}";
        }
    }

    /** 从 JSON 反序列化 */
    public static Message fromJson(String json) {
        try {
            return OBJECT_MAPPER.readValue(json, Message.class);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    // === Getters & Setters ===

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public String getSeq() { return seq; }
    public void setSeq(String seq) { this.seq = seq; }

    public Integer getCode() { return code; }
    public void setCode(Integer code) { this.code = code; }

    public Object getData() { return data; }
    public void setData(Object data) { this.data = data; }

    public String getTopic() { return topic; }
    public void setTopic(String topic) { this.topic = topic; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
}