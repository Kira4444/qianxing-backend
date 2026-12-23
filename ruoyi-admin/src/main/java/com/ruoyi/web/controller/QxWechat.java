package com.ruoyi.web.controller;

import com.wechat.pay.java.core.RSAPublicKeyConfig;
import com.wechat.pay.java.core.notification.*;
import com.wechat.pay.java.service.payments.model.Transaction;
import com.wechat.pay.java.service.payments.nativepay.NativePayService;
import com.wechat.pay.java.service.payments.nativepay.model.*;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpHeaders;
import java.time.*;

@Component
public class QxWechat {
    private NativePayService client;
    private NotificationParser parser;
    private String app, merchant, callback;

    private String env(String name) {
        String value=System.getenv("QX_"+name);
        if(value==null || value.isBlank()) throw new IllegalStateException("缺少 QX_"+name);
        return value;
    }
    public QxWechat() {
        if(!"true".equals(System.getenv("QX_NATIVE"))) return;
        app=env("APPID"); merchant=env("MCHID"); callback=env("NOTIFY_URL");
        if(!callback.startsWith("https://")) throw new IllegalArgumentException("请使用 HTTPS 回调");
        var config=new RSAPublicKeyConfig.Builder().merchantId(merchant)
            .merchantSerialNumber(env("SERIAL")).privateKeyFromPath(env("PRIVATE_KEY_PATH"))
            .publicKeyId(env("PUBLIC_KEY_ID")).publicKeyFromPath(env("PUBLIC_KEY_PATH"))
            .apiV3Key(env("API_V3_KEY")).build();
        client=new NativePayService.Builder().config(config).build();
        parser=new NotificationParser(config);
    }
    boolean enabled(){return client!=null;}
    String create(String no,int cents,String title,long expiry) {
        var r=new PrepayRequest();
        r.setMchid(merchant); r.setAppid(app); r.setOutTradeNo(no);
        r.setNotifyUrl(callback); r.setDescription("千星测评-"+title);
        r.setTimeExpire(Instant.ofEpochMilli(expiry).atOffset(ZoneOffset.ofHours(8))
            .format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        var a=new Amount(); a.setCurrency("CNY"); a.setTotal(cents); r.setAmount(a);
        return client.prepay(r).getCodeUrl();
    }
    Transaction query(String no){
        var r=new QueryOrderByOutTradeNoRequest(); r.setMchid(merchant); r.setOutTradeNo(no);
        return client.queryOrderByOutTradeNo(r);
    }
    Transaction parse(HttpHeaders h,String body){
        String ts=h.getFirst("Wechatpay-Timestamp");
        if(Math.abs(Instant.now().getEpochSecond()-Long.parseLong(ts))>300) throw new IllegalArgumentException();
        return parser.parse(new RequestParam.Builder().serialNumber(h.getFirst("Wechatpay-Serial"))
            .timestamp(ts).nonce(h.getFirst("Wechatpay-Nonce")).signature(h.getFirst("Wechatpay-Signature"))
            .body(body).build(),Transaction.class);
    }
    boolean matches(Transaction t){
        return enabled() && merchant.equals(t.getMchid()) && app.equals(t.getAppid());
    }
}
