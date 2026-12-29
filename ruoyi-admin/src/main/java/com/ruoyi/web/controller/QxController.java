package com.ruoyi.web.controller;

import com.google.gson.Gson;
import com.ruoyi.common.annotation.Anonymous;
import com.ruoyi.common.utils.SecurityUtils;
import com.wechat.pay.java.service.payments.model.Transaction;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.math.BigDecimal;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.dao.DuplicateKeyException;

@RestController
@RequestMapping("/qx")
public class QxController {
    public record Question(String q,String a,String b,int w,String axis,String statement){}
    public record Result(String name,String preview,String detail,String type,Map<String,String> typography){
        public Result(String name,String preview,String detail,String type){this(name,preview,detail,type,null);}
    }
    public record Item(int id,String title,String cat,String desc,BigDecimal price,boolean live,
                       String dimension,List<Question> questions,List<Result> results,String buyUrl,String scoring,
                       Map<String,Object> appearance,Map<String,String> intro){
        public Item(int id,String title,String cat,String desc,BigDecimal price,boolean live,
                    String dimension,List<Question> questions,List<Result> results,String buyUrl,String scoring,Map<String,Object> appearance){
            this(id,title,cat,desc,price,live,dimension,questions,results,buyUrl,scoring,appearance,null);
        }
        public Item(int id,String title,String cat,String desc,BigDecimal price,boolean live,
                    String dimension,List<Question> questions,List<Result> results,String buyUrl,String scoring){
            this(id,title,cat,desc,price,live,dimension,questions,results,buyUrl,scoring,null);
        }
        boolean pick(){return "pick".equals(scoring);}
        boolean multiphasic(){return "multiphasic".equals(scoring);}
        boolean soul(){return "soul".equals(scoring);}
        boolean fourAxis(){return "mbti".equals(scoring);}
    }
    public record Site(String headline,String subtitle,List<Item> items, Boolean courtLive, Boolean tarotLive){
        public Site {
            courtLive = !Boolean.FALSE.equals(courtLive);
            tarotLive = !Boolean.FALSE.equals(tarotLive);
        }
    }
    public record Config(int rev,Site site){}
    public record Submission(int id,int rev,List<Integer> answers,String channel,String scale,List<Integer> extra){
        public Submission(int id,int rev,List<Integer> answers,String channel){this(id,rev,answers,channel,null,null);}
    }
    public record Refund(String no,String reference){}
    private final JdbcTemplate db;
    private final QxWechat wx;
    private final Hot50 hot;
    private final String seed;
    private final String personality;
    private final String soulBook, multiphasic;
    private final Gson json=new Gson();
    private static final long TTL=30*60*1000;
    private final ClaimLinks links;
    public QxController(JdbcTemplate db,QxWechat wx,
        @org.springframework.beans.factory.annotation.Value("${qx.link-key:${token.secret}}") String linkSecret) throws Exception {
        this.links=new ClaimLinks(linkSecret);
        this.db=db;this.wx=wx;
        multiphasic=new ClassPathResource("multiphasic.json").getContentAsString(StandardCharsets.UTF_8);
        soulBook=new ClassPathResource("soul.json").getContentAsString(StandardCharsets.UTF_8);
        if(!Soul.valid(json.fromJson(soulBook,Item.class)))throw new IllegalStateException("Invalid soul.json");
        hot=new Hot50(new ClassPathResource("hot50.json").getContentAsString(StandardCharsets.UTF_8));
        seed=new ClassPathResource("qx.json").getContentAsString(StandardCharsets.UTF_8);
        personality=new ClassPathResource("mbti.json").getContentAsString(StandardCharsets.UTF_8);
    }
    private static void check(boolean ok){if(!ok)throw new IllegalArgumentException(com.ruoyi.common.utils.LocalizedText.get("qx.invalid"));}
    private String owner(String token){
        check(token!=null && token.matches("[0-9a-f]{64}"));
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));}
        catch(Exception e){throw new IllegalStateException(e);}
    }
    private String channel(String c){return c!=null && c.matches("[a-zA-Z0-9_-]{1,40}")?c:"direct";}
    private Config config(){
        return db.queryForObject("select rev,payload from qx_config where id=1",(r,rowIndex)->{
            String s=r.getString(2);
            Site site=json.fromJson(s.isEmpty()?seed:s,Site.class);
            // Older sites may already have edited prices, titles and visibility.
            Item extra=json.fromJson(personality,Item.class);
            if(site.items.stream().noneMatch(t->t.id==extra.id)){
                int at=site.items.indexOf(site.items.stream().filter(Item::soul).findFirst().orElse(null));
                site.items.add(at<0?site.items.size():at,extra);
            }
            if(site.items.stream().noneMatch(t->t.id==Soul.ID))site.items.add(json.fromJson(soulBook,Item.class));
            if(site.items.stream().noneMatch(t->t.id==Multiphasic.ID))site.items.add(json.fromJson(multiphasic,Item.class));
            for(Item item:site.items)if(item.fourAxis()){
                for(int i=0;i<item.questions.size();i++){
                    Question q=item.questions.get(i);
                    if(q.statement!=null&&!q.statement.isBlank())continue;
                    String prompt=extra.questions.stream().filter(d->d.q.equals(q.q)&&d.a.equals(q.a))
                        .map(Question::statement).findFirst().orElse(q.q+" 我的选择是“"+q.a+"”。");
                    item.questions.set(i,new Question(q.q,q.a,q.b,q.w,q.axis,prompt));
                }
            }
            hot.merge(site.items);
            return new Config(r.getInt(1),site);
        });
    }
    @Anonymous @GetMapping("/catalog")
    public Config catalog(){
        Config c=config(); Site s=c.site;
        return new Config(c.rev,new Site(s.headline,s.subtitle,s.items.stream().filter(Item::live)
            .map(t->new Item(t.id,t.title,t.cat,t.desc,t.price,true,t.dimension,
                (t.fourAxis()||t.soul()||t.multiphasic()||t.pick())?t.questions.stream().map(q->new Question(q.q,q.a,q.b,0,null,q.statement)).toList():t.questions,
                null,t.buyUrl,t.scoring,QuizAppearance.valid(t)?t.appearance:null,t.intro)).toList(),s.courtLive,s.tarotLive));
    }
    @Anonymous @PostMapping("/visit")
    public boolean visit(@RequestHeader("X-QX") String key,@RequestParam String source){
        try{db.update("insert into qx_visits values(?,?,?)",LocalDate.now(ZoneId.of("Asia/Shanghai")).toString(),owner(key),channel(source));}
        catch(DuplicateKeyException ignored){}
        return true;
    }
    @Anonymous @PostMapping("/submit")
    public Map<String,Object> submit(@RequestHeader("X-QX") String key,@RequestBody Submission input){
        String hash=owner(key);
        Config c=config();check(input.rev==c.rev);
        Item t=c.site.items.stream().filter(x->x.live&&x.id==input.id).findFirst().orElseThrow();
        check(input.answers!=null && input.answers.size()==t.questions.size());
        boolean multi7=t.multiphasic() && "multi7".equals(input.scale) && input.extra==null;
        boolean graded=t.fourAxis() && "likert7".equals(input.scale);
        check(t.pick()?"hot50v1".equals(input.scale)&&input.extra==null:t.soul()?"soul7".equals(input.scale):multi7 || graded || (input.scale==null&&input.extra==null));
        for(Integer a:input.answers)check(a!=null && a>=0 && (t.pick()||a<=(multi7||graded||t.soul()?6:1)));
        Map<String,Object> snapshot=new LinkedHashMap<>();
        snapshot.put("id",t.id);snapshot.put("rev",c.rev);snapshot.put("dimension",t.dimension);
        Result r;
        if(t.pick())r=Hot50.score(t,input.answers,snapshot);
        else if(t.multiphasic())r=Multiphasic.score(t,input.answers,multi7,snapshot);
        else if(t.soul()){
            Soul scoring=new Soul(t,input.answers);
            var prompts=scoring.followUps();
            if(!prompts.isEmpty() && input.extra==null)return Map.of("followUps",prompts);
            List<Integer> selections=input.extra==null?List.of():input.extra;
            check(scoring.accepts(selections));
            r=scoring.resolve(selections,snapshot);
        }else if(graded){
            var scores=Personality.ratings(t,input.answers);
            var prompts=Personality.followUps(scores);
            if(!prompts.isEmpty() && input.extra==null)return Map.of("followUps",prompts);
            List<Integer> extra=input.extra==null?List.of():input.extra;
            check(extra.size()==prompts.size()&&extra.stream().allMatch(v->v!=null&&(v==0||v==1)));
            r=Personality.graded(t,scores,extra,snapshot);
        }else r=t.fourAxis()?Personality.score(t,input.answers,snapshot):binary(t,input.answers,snapshot);
        if(r.typography!=null&&!r.typography.isEmpty())snapshot.put("typography",r.typography);
        snapshot.put("name",r.name);snapshot.put("preview",r.preview);
        // Intimate self-reflection results stay out of persistent order history.
        if(t.pick()&&t.cat.equals("情感关系")){
            return Map.of("result",snapshot,"detail",r.detail,"title",t.title,"state","FREE","cents",0,"privateResult",true);
        }
        String no="QX"+UUID.randomUUID().toString().replace("-","").substring(0,30);
        int cents=t.price.movePointRight(2).intValueExact();
        db.update("insert into qx_orders(order_no,owner_hash,created,title,channel,cents,state,result_json,detail) values(?,?,?,?,?,?,?,?,?)",
            no,hash,System.currentTimeMillis(),t.title,channel(input.channel),cents,cents==0?"FREE":"WAIT",json.toJson(snapshot),r.detail);
        return read(no,hash);
    }
    private Result binary(Item t,List<Integer> answers,Map<String,Object> snapshot){
        int score=0,total=0;
        for(int i=0;i<t.questions.size();i++){
            int a=answers.get(i),w=t.questions.get(i).w;
            total+=Math.abs(w);
            score+=w>0?w*a:-w*(1-a);
        }
        snapshot.put("score",Math.round(score*100.0/total));
        return t.results.get(score*2>total?1:0);
    }
    private Map<String,Object> read(String no,String hash){
        var row=db.queryForMap("select * from qx_orders where order_no=? and owner_hash=?",no,hash);
        return view(row);
    }
    private Map<String,Object> view(Map<String,Object> row){
        Map<String,Object> m=new HashMap<>();
        String state=(String)row.get("state");
        m.put("created",row.get("created"));m.put("canRedeem","WAIT".equals(state)&&row.get("qr")==null);m.put("nativeOn",wx.enabled());m.put("n",row.get("order_no"));m.put("title",row.get("title"));m.put("state",state);
        boolean unlocked=Set.of("FREE","PAID","REDEEMED").contains(state);
        var snapshot=json.fromJson((String)row.get("result_json"),Map.class);
        if(!unlocked&&(snapshot.containsKey("picks")||snapshot.containsKey("dimensions")||snapshot.containsKey("type")||snapshot.containsKey("soul"))){
            m.put("result",Map.of("id",snapshot.get("id"),"locked",true));
        }else m.put("result",snapshot);
        m.put("cents",row.get("cents"));m.put("expires",(long)row.get("created")+TTL);
        if(unlocked)m.put("detail",row.get("detail"));
        return m;
    }
    @Anonymous @GetMapping(value="/history",params="portrait")
    public ResponseEntity<byte[]> portrait(@RequestHeader("X-QX") String key,@RequestParam String portrait) throws java.io.IOException {
        var rows=db.queryForList("select result_json from qx_orders where order_no=? and owner_hash=? and state in ('REDEEMED','PAID','FREE')",
            String.class,portrait,owner(key));
        if(rows.isEmpty())return ResponseEntity.notFound().build();
        var result=json.fromJson(rows.get(0),com.google.gson.JsonObject.class);
        boolean soul=result.has("soul");
        var type=result.get(soul?"soul":"type");
        if(type==null||!type.getAsString().matches(soul?"0[1-9]|1[0-2]":"[EI][SN][TF][JP]"))return ResponseEntity.notFound().build();
        return reportArt(type.getAsString());
    }
    @PreAuthorize("@ss.hasPermi('qx:manage')") @GetMapping("/report-art")
    public ResponseEntity<byte[]> reportArt(@RequestParam String code) throws java.io.IOException {
        boolean soul=code.matches("0[1-9]|1[0-2]");
        if(!soul&&!code.matches("[EI][SN][TF][JP]"))return ResponseEntity.notFound().build();
        var art=new ClassPathResource((soul?"qx-art/soul-":"qx-art/portrait-")+code+".webp");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType("image/webp"))
            .body(art.getContentAsByteArray());
    }
    @Anonymous @GetMapping(value="/history",params="!portrait")
    public List<Map<String,Object>> history(@RequestHeader("X-QX") String key){
        return db.queryForList("select * from qx_orders where owner_hash=? order by created desc limit 200",owner(key))
            .stream().map(this::view).toList();
    }
    @Anonymous @PostMapping("/pay/{no}")
    public Map<String,Object> pay(@RequestHeader("X-QX") String key,@PathVariable String no){
        return atomic(()->payLocked(no,owner(key)));
    }
    private Map<String,Object> payLocked(String no,String hash){
        var m=view(lockOrder(no,hash));
        if(!"WAIT".equals(m.get("state")))return m;
        if(!wx.enabled()){m.put("message",com.ruoyi.common.utils.LocalizedText.get("qx.off"));return m;}
        long expiry=(long)m.get("expires");
        String qr=db.queryForObject("select qr from qx_orders where order_no=?",String.class,no);
        if(expiry<System.currentTimeMillis()+65000){m.put("message",com.ruoyi.common.utils.LocalizedText.get("qx.expired"));return m;}
        if(qr==null){
            qr=wx.create(no,(int)m.get("cents"),(String)m.get("title"),expiry);
            db.update("update qx_orders set qr=? where order_no=? and state='WAIT'",qr,no);
        }
        m.put("url",qr);return m;
    }
    @Anonymous @PostMapping("/status/{no}")
    public Map<String,Object> status(@RequestHeader("X-QX") String key,@PathVariable String no){
        String hash=owner(key);var m=read(no,hash);
        if(wx.enabled()&&"WAIT".equals(m.get("state"))) reconcile(no);
        return read(no,hash);
    }
    private void reconcile(String no){
        long now=System.currentTimeMillis();
        if(db.update("update qx_orders set next_check=? where order_no=? and state='WAIT' and next_check<=? and qr is not null",now+15000,no,now)==0)return;
        Transaction t=wx.query(no);
        check(no.equals(t.getOutTradeNo())&&wx.matches(t));
        if(t.getTradeState()==Transaction.TradeStateEnum.SUCCESS) settle(t);
        else if(t.getTradeState()==Transaction.TradeStateEnum.CLOSED)
            db.update("update qx_orders set state='CLOSED' where order_no=? and state='WAIT'",no);
    }
    void settle(Transaction t){
        check(wx.matches(t)&&t.getTradeState()==Transaction.TradeStateEnum.SUCCESS
            &&t.getTradeType()==Transaction.TradeTypeEnum.NATIVE&&"CNY".equals(t.getAmount().getCurrency())
            &&t.getTransactionId()!=null&&!t.getTransactionId().isBlank());
        int cents=t.getAmount().getTotal();check(cents>0);
        long paid=OffsetDateTime.parse(t.getSuccessTime()).toInstant().toEpochMilli();
        if(db.update("update qx_orders set state='PAID',wx_id=?,paid=? where order_no=? and cents=? and state='WAIT'",
            t.getTransactionId(),paid,t.getOutTradeNo(),cents)==0){
            check(db.queryForObject("select count(*) from qx_orders where order_no=? and wx_id=? and cents=? and state in ('PAID','REFUNDED')",
                Integer.class,t.getOutTradeNo(),t.getTransactionId(),cents)==1);
        }
    }
    @Anonymous @PostMapping("/notify")
    public ResponseEntity<Void> notifyPayment(@RequestHeader HttpHeaders headers,@RequestBody byte[] body){
        try{settle(wx.parse(headers,new String(body,StandardCharsets.UTF_8)));return ResponseEntity.noContent().build();}
        catch(Exception e){return ResponseEntity.status(400).build();}
    }
    @PreAuthorize("@ss.hasPermi('qx:manage')") @GetMapping("/ops")
    public Map<String,Object> ops(@RequestParam(defaultValue="") String no,@RequestParam(defaultValue="0") int page){
        check(page>=0&&page<100000&&no.matches("[A-Za-z0-9]*"));
        LocalDate day=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        long start=day.atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli();
        return Map.of("config",config(),"nativeOn",wx.enabled(),
          "visits",db.queryForObject("select count(*) from qx_visits where day_key=?",Integer.class,day.toString()),
          "completed",db.queryForObject("select count(distinct owner_hash) from qx_orders where created>=?",Integer.class,start),
          "redeemed",db.queryForObject("select count(*) from qx_voucher where used_at>=?",Integer.class,start),
          "sales",db.queryForMap("select count(*) as qty,coalesce(sum(cents),0) as amount from qx_orders where paid>=? and state='PAID'",start),
          "channels",db.queryForList("select channel,count(*) as qty from qx_visits where day_key=? group by channel",day.toString()),
          "orders",db.queryForList("select order_no,title,created,channel,cents,state,wx_id,paid,refund_ref,refund_by,refunded,result_json from qx_orders where order_no like ? order by created desc limit 100 offset ?",no+"%",page*100));
    }
    @PreAuthorize("@ss.hasPermi('qx:manage')") @PostMapping("/save")
    public boolean save(@RequestBody Config c){
        Set<Integer> ids=new HashSet<>();
        for(Item t:c.site.items){
            if(t.buyUrl!=null&&!t.buyUrl.isBlank()){
                var u=java.net.URI.create(t.buyUrl);
                check(t.buyUrl.length()<=1500&&"https".equals(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null);
            }
            check(ids.add(t.id)&&t.id>0&&!t.title.isBlank()&&t.title.length()<=32&&!t.cat.isBlank()
                &&t.questions.size()>0&&t.questions.size()<=200);
            check(t.soul()==(t.id==Soul.ID));
            check(t.multiphasic()==(t.id==Multiphasic.ID));
            check(hot.valid(t)&&QuizAppearance.valid(t));
            if(t.soul())check(Soul.valid(t));
            else if(t.multiphasic())check(Multiphasic.valid(t,json.fromJson(multiphasic,Item.class)));
            else if(t.fourAxis())check(Personality.valid(t));
            else if(!t.pick())check(t.scoring==null&&t.results.size()==2);
            if(t.intro!=null)t.intro.forEach((field,text)->check(
                text!=null && (java.util.Set.of("guide","notice","paid","claim","free").contains(field)
                    ? text.length()<=600
                    : field.matches("style_(title|cat|desc|guide|notice|paid|claim|price|free)")
                      && text.matches("(default|#[a-fA-F0-9]{6})/(0|1[2-9]|2[0-9]|3[0-6])/[01]{3}"))));
            int cents=t.price.movePointRight(2).intValueExact();check(cents>=0);
            if(!t.soul())for(Question q:t.questions)check(!q.q.isBlank()&&!q.a.isBlank()&&!q.b.isBlank()&&q.w!=0&&q.w>=-100&&q.w<=100);
            for(Result r:t.results){
                check(!r.name.isBlank()&&!r.preview.isBlank()&&!r.detail.isBlank());
                if(r.typography!=null)r.typography.forEach((key,value)->check(
                    (t.soul()||t.fourAxis())&&java.util.Set.of("name","preview","heading","body").contains(key)
                    &&value!=null&&value.matches("(default|#[a-fA-F0-9]{6})/(0|1[2-9]|2[0-9]|3[0-6])/[01]{3}")));
            }
        }
        check(db.update("update qx_config set payload=?,rev=rev+1 where id=1 and rev=?",json.toJson(c.site),c.rev)==1);
        return true;
    }
    @PreAuthorize("@ss.hasPermi('qx:manage')") @PostMapping("/check/{no}")
    public boolean verify(@PathVariable String no){check(wx.enabled());reconcile(no);return true;}
    @PreAuthorize("@ss.hasPermi('qx:manage')") @PostMapping("/refund-record")
    public boolean refund(@RequestBody Refund r){
        check(r.reference.matches("[A-Za-z0-9_-]{6,80}"));
        check(db.update("update qx_orders set state='REFUNDED',refund_ref=?,refund_by=?,refunded=? where order_no=? and state='PAID'",
          r.reference,SecurityUtils.getUsername(),System.currentTimeMillis(),r.no)==1);
        return true;
    }
    public record Issue(int itemId,int count,int days,int rev){}
    public record Voucher(String voucher){}
    public record Disable(String batch,String digest){}
    private static final java.security.SecureRandom RNG=new java.security.SecureRandom();
    private <T> T atomic(java.util.function.Supplier<T> work){
        var mgr=new org.springframework.jdbc.datasource.DataSourceTransactionManager(db.getDataSource());
        return new org.springframework.transaction.support.TransactionTemplate(mgr).execute(s->work.get());
    }
    @PreAuthorize("@ss.hasPermi('qx:manage')") @PostMapping("/vouchers/issue")
    public Map<String,Object> issue(@RequestBody Issue req){
        check(req.count>=1&&req.count<=500&&req.days>=1&&req.days<=3650);
        Config c=config();check(c.rev==req.rev);
        Item item=c.site.items.stream().filter(t->t.id==req.itemId&&t.live&&t.price.signum()>0).findFirst().orElseThrow();
        String batch=UUID.randomUUID().toString().replace("-","").substring(0,16);
        long now=System.currentTimeMillis(),expires=now+req.days*86400000L;
        return atomic(()->{
            List<String> codes=new ArrayList<>();
            List<Object[]> rows=new ArrayList<>();
            Set<String> suffixes=new HashSet<>();
            for(int i=0;i<req.count;i++){
                String suffix;
                do {
                    StringBuilder b=new StringBuilder();
                    for(int k=0;k<6;k++)b.append(ClaimLinks.ALPHABET.charAt(RNG.nextInt(32)));
                    suffix=b.toString();
                }while(!suffixes.add(suffix));
                String token=links.issue(batch,suffix);
                String code="QX-"+token.substring(0,5)+"-"+token.substring(5,10)+"-"+token.substring(10,15)+"-"+token.substring(15);
                rows.add(new Object[]{ClaimLinks.digest("QX"+token),suffix,batch,item.id,item.title,
                    item.price.movePointRight(2).intValueExact(),now,expires});
                codes.add(code);
            }
            db.batchUpdate("insert into qx_voucher(digest,suffix,batch_id,item_id,title,cents,created,expires) values (?,?,?,?,?,?,?,?)",rows);
            return Map.of("batch",batch,"expires",expires,"codes",codes,"title",item.title);
        });
    }
    @PreAuthorize("@ss.hasPermi('qx:manage')") @GetMapping("/vouchers")
    public Map<String,Object> vouchers(@RequestParam(defaultValue="") String batch,@RequestParam String state,@RequestParam int page){
        check(page>=0&&page<100000&&batch.matches("[a-f0-9]{0,16}"));
        String filter=switch(state){
            case "ALL"->"";
            case "USED"->" and used_at is not null";
            case "DISABLED"->" and disabled is not null";
            case "READY"->" and disabled is null and used_at is null and expires>="+System.currentTimeMillis();
            case "EXPIRED"->" and disabled is null and used_at is null and expires<"+System.currentTimeMillis();
            default->throw new IllegalArgumentException();
        };
        String from=" from qx_voucher where batch_id like ?"+filter;
        return Map.of("rows",db.queryForList("select *"+from+" order by created desc,digest limit 50 offset ?",batch+"%",page*50),
          "total",db.queryForObject("select count(*)"+from,Integer.class,batch+"%"),"now",System.currentTimeMillis());
    }
    @PreAuthorize("@ss.hasPermi('qx:manage')") @PostMapping("/vouchers/link")
    public Map<String,Object> voucherLink(@RequestBody Disable ref){
        check(ref.batch.matches("[a-f0-9]{16}")&&ref.digest.matches("[a-f0-9]{64}"));
        var row=db.queryForMap("select suffix,disabled,used_at,expires from qx_voucher where batch_id=? and digest=?",ref.batch,ref.digest);
        String token=links.forRecord(ref.batch,(String)row.get("suffix"),ref.digest);
        return Map.of("token",token,"alternate",!ClaimLinks.digest("QX"+token).equals(ref.digest),
            "ready",row.get("disabled")==null&&row.get("used_at")==null&&(long)row.get("expires")>System.currentTimeMillis());
    }
    @PreAuthorize("@ss.hasPermi('qx:manage')") @PostMapping("/vouchers/disable")
    public Map<String,Integer> disable(@RequestBody Disable d){
        check(d.batch.matches("[a-f0-9]{16}")&&d.digest.matches("([a-f0-9]{64})?"));
        long now=System.currentTimeMillis();
        return Map.of("changed",db.update("update qx_voucher set disabled=? where batch_id=? and (digest=? or ?='') and disabled is null and used_at is null and expires>?",
            now,d.batch,d.digest,d.digest,now));
    }
    private Map<String,Object> lockOrder(String no,String hash){
        return db.queryForMap("select * from qx_orders where order_no=? and owner_hash=? for update",no,hash);
    }
    @Anonymous @PostMapping("/redeem/{no}")
    public Map<String,Object> redeem(@RequestHeader("X-QX") String key,@PathVariable String no,@RequestBody Voucher input){
        String hash=owner(key);
        check(input.voucher!=null&&input.voucher.length()<=80);
        String raw=input.voucher.replaceAll("[-\\s]","").toUpperCase(Locale.ROOT);
        check(raw.matches("QX[A-HJ-NP-Z2-9]{20}"));
        return atomic(()->{
            var row=lockOrder(no,hash);
            if("REDEEMED".equals(row.get("state")))return view(row);
            check("WAIT".equals(row.get("state"))&&row.get("qr")==null);
            int item=json.fromJson((String)row.get("result_json"),com.google.gson.JsonObject.class).get("id").getAsInt();
            long now=System.currentTimeMillis();
            int changed=db.update("update qx_voucher set used_at=?,order_no=? where digest=? and item_id=? and used_at is null and disabled is null and expires>?",
                now,no,links.resolve(db,raw),item,now);
            if(changed==0)return Map.of("message",com.ruoyi.common.utils.LocalizedText.get("qx.unavailable"));
            check(db.update("update qx_orders set state='REDEEMED' where order_no=? and state='WAIT' and qr is null",no)==1);
            return read(no,hash);
        });
    }
    // A preview request must never spend an entitlement.
    @Anonymous @PostMapping("/claim-info")
    public Map<String,Object> claimInfo(@RequestHeader("X-QX") String key,@RequestBody Voucher input){
        String hash=owner(key);
        if(input.voucher==null||!input.voucher.matches("[A-HJ-NP-Z2-9]{20}"))return Map.of("status","INVALID");
        var rows=db.queryForList("select item_id,title,order_no,disabled,expires from qx_voucher where digest=?",links.resolve(db,"QX"+input.voucher));
        if(rows.isEmpty())return Map.of("status","INVALID");
        var link=rows.get(0);
        if(link.get("order_no")!=null){
            var orders=db.queryForList("select * from qx_orders where order_no=? and owner_hash=? and state='REDEEMED'",link.get("order_no"),hash);
            if(orders.isEmpty())return Map.of("status","USED");
            return Map.of("status","MINE","report",view(orders.get(0)));
        }
        if(link.get("disabled")!=null)return Map.of("status","DISABLED");
        if((long)link.get("expires")<=System.currentTimeMillis())return Map.of("status","EXPIRED");
        return Map.of("status","READY","itemId",link.get("item_id"),"title",link.get("title"),"expires",link.get("expires"));
    }
}

