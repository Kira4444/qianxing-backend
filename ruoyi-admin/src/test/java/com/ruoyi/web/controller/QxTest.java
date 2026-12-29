package com.ruoyi.web.controller;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.http.HttpHeaders;
import java.nio.file.*;
import java.util.*;
import com.wechat.pay.java.service.payments.model.*;
import com.ruoyi.web.controller.QxController.*;

class QxTest {
    static class Fake extends QxWechat {
        Transaction tx;
        boolean enabled(){return true;}
        boolean matches(Transaction t){return "ours".equals(t.getMchid());}
        String create(String no,int cents,String title,long expiry){return "test:"+no;}
        Transaction query(String no){return tx;}
    }
    Fake gateway=new Fake(); JdbcTemplate db;
    QxController api;
    String key="a".repeat(64);
    @BeforeEach void init() throws Exception{
        db=new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"));
        for(String sql:Files.readString(Path.of("../sql/qx.sql")).split(";"))if(!sql.isBlank())db.execute(sql);
        for(String sql:Files.readString(Path.of("../sql/qx-voucher.sql")).split(";"))if(!sql.isBlank())db.execute(sql);
        api=new QxController(db,gateway,"only-for-automated-tests");
    }
    @Test void independentActivityVisibility(){
        Site initial=api.catalog().site();
        assertTrue(initial.courtLive());
        assertTrue(initial.tarotLive());
        for(boolean court:new boolean[]{false,true})for(boolean tarot:new boolean[]{false,true}){
            Config c=(Config)api.ops("",0).get("config");
            Site s=c.site();
            assertTrue(api.save(new Config(c.rev(),new Site(s.headline(),s.subtitle(),s.items(),court,tarot))));
            Site visible=api.catalog().site();
            assertEquals(court,visible.courtLive());
            assertEquals(tarot,visible.tarotLive());
            assertEquals(initial.items().size(),visible.items().size());
        }
    }
    private void style(Config c,int id,Map<String,Object> values){
        List<Item> items=c.site().items();
        Item t=items.stream().filter(i->i.id()==id).findFirst().orElseThrow();
        items.set(items.indexOf(t),new Item(id,t.title(),t.cat(),t.desc(),t.price(),t.live(),t.dimension(),
            t.questions(),t.results(),t.buyUrl(),t.scoring(),values));
    }

    private Map<String,Object> unlockMulti(Map<String,Object> report){
        assertEquals("WAIT",report.get("state"));
        assertEquals(199,((Number)report.get("cents")).intValue());
        assertEquals(true,((Map<?,?>)report.get("result")).get("locked"));
        assertFalse(((Map<?,?>)report.get("result")).containsKey("dimensions"));
        assertNull(report.get("detail"));
        var code=(String)((List<?>)api.issue(new Issue(11,1,30,0)).get("codes")).get(0);
        return api.redeem(key,(String)report.get("n"),new Voucher(code));
    }
    @Test void freeCollectionKeepsOriginalPrices(){
        var catalog=api.catalog().site().items();
        assertEquals(44,catalog.stream().filter(Item::pick).count());
        for(Item t:catalog)if(t.pick()){
            assertEquals(0,t.price().signum());
            assertFalse(Set.of(7,10,11,5023,5041,5045,5048).contains(t.id()));
            assertTrue(t.questions().stream().allMatch(q->q.axis()==null&&q.w()==0));
            assertNull(t.results());
            if(Set.of("profile","words").contains(t.dimension()))assertTrue(t.questions().size()>=24);
            var answers=Collections.nCopies(t.questions().size(),1);
            var order=api.submit(key,new Submission(t.id(),0,answers,"test","hot50v1",null));
            assertEquals(0,order.get("cents"));
            assertEquals("FREE",order.get("state"));
            assertEquals(t.cat().equals("情感关系"),order.containsKey("privateResult"));
            assertFalse(((List<?>)((Map<?,?>)order.get("result")).get("picks")).isEmpty());
            assertNotNull(order.get("detail"));
            assertThrows(Exception.class,()->api.issue(new Issue(t.id(),1,30,0)));
            assertThrows(Exception.class,()->api.submit(key,new Submission(t.id(),0,answers,"test")));
            assertThrows(Exception.class,()->api.submit(key,new Submission(t.id(),0,Collections.nCopies(answers.size(),4000001),"test","hot50v1",null)));
        }else if(Set.of(7,10,11).contains(t.id()))assertTrue(t.price().signum()>0);
        var privateIds=catalog.stream().filter(t->t.pick()&&t.cat().equals("情感关系")).map(Item::id).toList();
        assertTrue(api.history(key).stream().noneMatch(r->privateIds.contains(((Number)((Map<?,?>)r.get("result")).get("id")).intValue())));
    }
    @Test void multiphasicSevenLevels() {
        var answers=new ArrayList<>(Collections.nCopies(48,3));
        for(int i=0;i<=6;i++){
            answers.set(0,i);
            answers.set(11,6-i);
            answers.set(22,i);
            answers.set(33,6-i);
            var report=unlockMulti(api.submit(key,new Submission(11,0,answers,"test","multi7",null)));
            var result=(Map<?,?>)report.get("result");
            assertEquals((double)Math.round(i*100.0/6),((Map<?,?>)result.get("dimensions")).get("0"));
            assertEquals((double)Math.round((24-Math.abs(i-3))*100.0/24),result.get("score"));
        }
        answers.set(0,7);
        assertThrows(Exception.class,()->api.submit(key,new Submission(11,0,answers,"test","multi7",null)));
    }
    @Test void multiphasicReport() {
        Item pub=api.catalog().site().items().stream().filter(Item::multiphasic).findFirst().orElseThrow();
        assertEquals(48,pub.questions().size());
        assertTrue(pub.questions().stream().allMatch(q->q.axis()==null&&q.w()==0));
        var answers=new ArrayList<>(Collections.nCopies(48,0));
        assertThrows(Exception.class,()->api.submit(key,new Submission(11,0,answers.subList(1,48),"test",null,null)));
        answers.set(1,1);
        answers.set(23,1);
        for(int i=44;i<48;i++)answers.set(i,1);
        var report=api.submit(key,new Submission(11,0,answers,"test",null,null));
        report=unlockMulti(report);
        var result=(Map<?,?>)report.get("result");
        assertEquals(100d,result.get("score"));
        var scores=(Map<?,?>)result.get("dimensions");
        assertEquals(11,scores.size());
        assertEquals(100d,scores.get("1"));
        assertEquals(50d,scores.get("0"));
        assertEquals(report.get("detail"),api.history(key).get(0).get("detail"));
    }
    @Test void reportEditor() throws Exception{
        for(String style:List.of("red/14/001","#aa33cc/24/100")){
            Config c=(Config)api.ops("",0).get("config");
            for(Item x:c.site().items())if(x.id()==7||x.id()==10){
                for(int i=0;i<x.results().size();i++){
                    var r=x.results().get(i);
                    assertTrue(api.reportArt(r.type()).getBody().length>100);
                    x.results().set(i,new Result(r.name(),r.preview(),r.detail(),r.type(),Map.of("name",style)));
                }
            }
            if(style.startsWith("red"))assertThrows(Exception.class,()->api.save(c));
            else api.save(c);
        }
        assertEquals(404,api.reportArt("../").getStatusCode().value());
        Config saved=(Config)api.ops("",0).get("config");
        for(Item x:saved.site().items())if(x.id()==7||x.id()==10)
            assertEquals("#aa33cc/24/100",x.results().get(0).typography().get("name"));
        assertTrue(api.catalog().site().items().stream().allMatch(x->x.results()==null));
    }
    @Test void introTypography(){
        for(String style:List.of("red/14/001","#123456/45/000","default/16/111","#aa33cc/24/100")){
            Config c=(Config)api.ops("",0).get("config");
            var list=c.site().items();
            Item x=list.stream().filter(i->i.id()==7).findFirst().orElseThrow();
            list.set(list.indexOf(x),new Item(x.id(),x.title(),x.cat(),x.desc(),x.price(),x.live(),x.dimension(),
                x.questions(),x.results(),x.buyUrl(),x.scoring(),x.appearance(),Map.of("style_title",style)));
            if(style.contains("red")||style.contains("/45/"))assertThrows(Exception.class,()->api.save(c));
            else{
                api.save(c);
                assertEquals(style,api.catalog().site().items().stream().filter(i->i.id()==7).findFirst().orElseThrow().intro().get("style_title"));
            }
        }
    }
    @Test void appearanceRoundTrip(){
        Config c=(Config)api.ops("",0).get("config");
        assertTrue(c.site().items().stream().allMatch(t->t.appearance()==null));
        style(c,7,Map.of("primaryColor","#aB1245","fontSize",24,"animation","fade","shadow",false));
        style(c,10,Map.of("particleCount",0,"nextDelay",150,"clickEffect","crystal"));
        assertTrue(api.save(c));
        Config saved=(Config)api.ops("",0).get("config");
        for(Item t:api.catalog().site().items()){
            if(t.id()!=7&&t.id()!=10)continue;
            assertEquals(saved.site().items().stream().filter(i->i.id()==t.id()).findFirst().orElseThrow().appearance(),t.appearance());
            assertNull(t.results());
            assertTrue(t.questions().stream().allMatch(q->q.axis()==null&&q.w()==0));
            if(t.id()==7)assertEquals(false,t.appearance().get("shadow"));
            else assertEquals(0d,t.appearance().get("particleCount"));
        }
        style(saved,7,Map.of());
        assertTrue(api.save(saved));
        assertTrue(api.catalog().site().items().stream().filter(Item::fourAxis).findFirst().orElseThrow().appearance().isEmpty());
    }

    @Test void invalidStyleCannotChangePublishedConfig(){
        Config c=(Config)api.ops("",0).get("config");
        for(Map<String,Object> input:List.<Map<String,Object>>of(
            Map.of("unknown",true),Map.of("animation","bounce"),Map.of("backgroundColor","url(file)"),
            Map.of("optionSize",13.2),Map.of("nextDelay",801),Map.of("duration","250"),
            Map.of("smooth",1),Map.of("particleCount",-1),Map.of("clickEffect",List.of("spark")))){
            style(c,10,input);
            assertThrows(IllegalArgumentException.class,()->api.save(c));
        }
        style(c,10,null);
        style(c,1,Map.of("duration",250));
        assertThrows(IllegalArgumentException.class,()->api.save(c));
        assertEquals(0,api.catalog().rev());
    }

    String order(int id){
        var r=api.submit(key,new Submission(id,0,List.of(0,1,1),"test"));
        assertEquals(id==3,r.containsKey("detail"));
        return (String)r.get("n");
    }
    Transaction tx(String n){
        var t=new Transaction(); t.setMchid("ours");t.setOutTradeNo(n);t.setTransactionId("wx001");
        t.setSuccessTime("2026-12-16T12:00:00+08:00");
        t.setTradeState(Transaction.TradeStateEnum.SUCCESS);t.setTradeType(Transaction.TradeTypeEnum.NATIVE);
        var a=new TransactionAmount();a.setTotal(990);a.setCurrency("CNY");t.setAmount(a);return t;
    }
    @Test void soulTiesAndPermissions() throws Exception {
        Config c=(Config)api.ops("",0).get("config");
        Item soul=c.site().items().stream().filter(Item::soul).findFirst().orElseThrow();
        assertTrue(Soul.valid(soul));
        var pub=api.catalog().site().items().stream().filter(Item::soul).findFirst().orElseThrow();
        assertNull(pub.results());
        assertTrue(pub.questions().stream().allMatch(q->q.axis()==null&&q.w()==0));
        var same=Collections.nCopies(36,3);
        var prompts=(List<?>)api.submit(key,new Submission(10,0,same,"test","soul7",null)).get("followUps");
        assertEquals(2,prompts.size());
        assertEquals(13,((List<?>)prompts.get(0)).size());
        assertThrows(Exception.class,()->api.submit(key,new Submission(10,0,same,"test","soul7",List.of(1,1))));
        assertThrows(Exception.class,()->api.submit(key,new Submission(10,0,same,"test","soul7",List.of(0,12))));
        assertThrows(Exception.class,()->api.submit(key,new Submission(10,0,Collections.nCopies(36,0),"test")));
        assertThrows(Exception.class,()->api.submit(key,new Submission(10,0,Collections.nCopies(36,7),"test","soul7",null)));
        assertEquals(0,db.queryForObject("select count(*) from qx_orders",Integer.class));
        var order=api.submit(key,new Submission(10,0,same,"test","soul7",List.of(10,0)));
        assertEquals(Map.of("id",10d,"locked",true),order.get("result"));
        assertFalse(order.containsKey("detail"));
        String no=(String)order.get("n");
        assertEquals(order.get("result"),api.history(key).get(0).get("result"));
        assertEquals(404,api.portrait(key,no).getStatusCode().value());
        assertFalse(use(no,make()));
        var code=(String)((List<?>)api.issue(new Issue(10,1,30,0)).get("codes")).get(0);
        var unlocked=api.redeem(key,no,new Voucher(code));
        var result=(Map<?,?>)unlocked.get("result");
        assertEquals("11",result.get("soul"));
        assertEquals("01",result.get("secondary"));
        assertFalse(result.containsKey("type"));
        assertEquals(12,((List<?>)result.get("ranks")).size());
        assertEquals(404,api.portrait("b".repeat(64),no).getStatusCode().value());
        assertEquals(200,api.portrait(key,no).getStatusCode().value());
        assertEquals(result,api.history(key).get(0).get("result"));
    }

    @Test void soulRanking(){
        Config c=(Config)api.ops("",0).get("config");
        Item t=c.site().items().stream().filter(Item::soul).findFirst().orElseThrow();
        for(Result r:t.results()){
            var answers=t.questions().stream().map(q->q.axis().equals(r.type())?3-3*q.w():3).toList();
            Soul one=new Soul(t,answers);
            assertEquals(1,one.followUps().size());
            assertEquals(12,one.followUps().get(0).size());
            var snapshot=new HashMap<String,Object>();
            assertEquals(r,one.resolve(List.of(0),snapshot));
            assertNotEquals(r.type(),snapshot.get("secondary"));
            var ranks=(List<?>)snapshot.get("ranks");
            assertEquals(100L,((Map<?,?>)ranks.get(0)).get("score"));
        }
        var pair=t.questions().stream().map(q->Set.of("04","05").contains(q.axis())?3-q.w():3).toList();
        Soul tie=new Soul(t,pair);
        assertEquals(1,tie.followUps().size());
        var outcome=new HashMap<String,Object>();
        assertEquals("05",tie.resolve(List.of(1),outcome).type());
        assertEquals("04",outcome.get("secondary"));
        var unique=t.questions().stream().map(q->q.axis().equals("05")?3-2*q.w():q.axis().equals("09")?3-q.w():3).toList();
        Soul clear=new Soul(t,unique);
        assertTrue(clear.followUps().isEmpty());
        assertEquals("05",clear.resolve(List.of(),outcome).type());
        assertEquals("09",outcome.get("secondary"));
        t.questions().set(0,t.questions().get(1));
        assertThrows(Exception.class,()->api.save(c));
    }

    @Test void ratingsAndTies(){
        Item t=((Config)api.ops("",0).get("config")).site().items().get(6);
        assertEquals(28,api.catalog().site().items().get(6).questions().stream().map(Question::statement).distinct().count());
        for(Result r:t.results()){
            var a=t.questions().stream().map(q->r.type().contains(q.axis().substring(0,1))==(q.w()>0)?0:6).toList();
            var snapshot=new HashMap<String,Object>();
            assertEquals(r.type(),Personality.graded(t,Personality.ratings(t,a),List.of(),snapshot).type());
            assertEquals(42,snapshot.get("perAxis"));
        }
        var neutral=new ArrayList<>(Collections.nCopies(28,3));
        var response=api.submit(key,new Submission(7,0,neutral,"test","likert7",null));
        assertEquals(4,((List<?>)response.get("followUps")).size());
        assertEquals(0,db.queryForObject("select count(*) from qx_orders",Integer.class));
        assertThrows(Exception.class,()->api.submit(key,new Submission(7,0,neutral,"test","likert7",List.of(1))));
        var order=api.submit(key,new Submission(7,0,neutral,"test","likert7",List.of(0,1,0,1)));
        assertEquals(true,((Map<?,?>)order.get("result")).get("locked"));
        String no=(String)order.get("n");
        var voucher=(String)((List<?>)api.issue(new Issue(7,1,30,0)).get("codes")).get(0);
        var result=(Map<?,?>)api.redeem(key,no,new Voucher(voucher)).get("result");
        assertEquals("ENTP",result.get("type"));
        assertEquals("likert7",result.get("scale"));
        assertEquals(42d,result.get("perAxis"));
        assertEquals(Map.of("EI",21d,"SN",21d,"TF",21d,"JP",21d),result.get("votes"));
        assertEquals(result,api.history(key).get(0).get("result"));
        assertEquals("ENTP",Personality.graded(t,Personality.ratings(t,neutral),List.of(0,1,0,1),new HashMap<>()).type());
        neutral.set(0,2);
        assertEquals(1,Personality.ratings(t,neutral).get("EI"));
        neutral.set(0,0);
        assertEquals(3,Personality.ratings(t,neutral).get("EI"));
        neutral.set(1,1);
        assertEquals(-2,Personality.ratings(t,neutral).get("SN"));
        var partial=api.submit(key,new Submission(7,0,neutral,"test","likert7",null));
        assertEquals(2,((List<?>)partial.get("followUps")).size());
        assertEquals("ENFP",Personality.graded(t,Personality.ratings(t,neutral),List.of(1,1),new HashMap<>()).type());
        assertThrows(Exception.class,()->api.submit(key,new Submission(7,0,neutral,"test","likert7",List.of(1,2))));
        assertThrows(Exception.class,()->api.submit(key,new Submission(7,0,neutral,"test","unknown",null)));
        assertEquals(1,db.queryForObject("select count(*) from qx_orders",Integer.class));
        neutral.set(0,7);
        assertThrows(Exception.class,()->api.submit(key,new Submission(7,0,neutral,"test","likert7",null)));
    }

    @Test void allSixteenTypes() throws Exception {
        Item mbti=((Config)api.ops("",0).get("config")).site().items().get(6);
        assertTrue(Personality.valid(mbti));
        assertEquals(28,mbti.questions().stream().map(Question::q).distinct().count());
        assertEquals(16,mbti.results().stream().map(Result::detail).distinct().count());
        Item publicItem=api.catalog().site().items().get(6);
        assertNull(publicItem.results());
        assertTrue(publicItem.questions().stream().allMatch(q->q.w()==0 && q.axis()==null));
        for(String type:mbti.results().stream().map(Result::type).toList()){
            var answers=mbti.questions().stream().map(q->
                (type.contains(q.axis().substring(0,1))==(q.w()>0))?0:1).toList();
            var order=api.submit(key,new Submission(7,0,answers,"test"));
            assertFalse(order.containsKey("detail"));
            assertEquals(Map.of("id",7d,"locked",true),order.get("result"));
            assertEquals(404,api.portrait(key,(String)order.get("n")).getStatusCode().value());
            var codeForType=((List<String>)api.issue(new Issue(7,1,30,0)).get("codes")).get(0);
            var redeemed=api.redeem(key,(String)order.get("n"),new Voucher(codeForType));
            assertEquals(404,api.portrait("b".repeat(64),(String)order.get("n")).getStatusCode().value());
            byte[] art=api.portrait(key,(String)order.get("n")).getBody();
            assertNotNull(art);
            assertTrue(art.length>20);
            assertEquals("RIFF",new String(art,0,4,java.nio.charset.StandardCharsets.US_ASCII));
            assertEquals("WEBP",new String(art,8,4,java.nio.charset.StandardCharsets.US_ASCII));
            assertEquals(art.length-8,java.nio.ByteBuffer.wrap(art).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(4));
            var result=(Map)redeemed.get("result");
            assertEquals(type,result.get("type"));
            assertTrue(result.get("name").toString().startsWith(type));
            assertEquals(4,((Map)result.get("votes")).size());
            assertEquals(199,order.get("cents"));
        }
        var mixed=api.submit(key,new Submission(7,0,Collections.nCopies(28,0),"test"));
        String n=(String)mixed.get("n");
        assertEquals(Map.of("id",7d,"locked",true),api.history(key).stream().filter(r->n.equals(r.get("n"))).findFirst().get().get("result"));
        assertFalse(use(n,make()));
        var code=((List<String>)api.issue(new Issue(7,1,30,0)).get("codes")).get(0);
        assertTrue(use(n,code));
        var actual=(Map)api.status(key,n).get("result");
        assertEquals("ENFJ",actual.get("type"));
        assertFalse(actual.containsKey("scale"));
        assertEquals(7d,actual.get("perAxis"));
        assertEquals(Map.of("EI",4d,"SN",3d,"TF",3d,"JP",4d),actual.get("votes"));
        assertTrue(api.status(key,n).get("detail").toString().contains("本周小练习"));
        assertThrows(Exception.class,()->api.submit(key,new Submission(7,0,List.of(1),"test")));
    }
    @Test void legacyQuestionsGetStatementsWithoutRewritingSavedConfig(){
        Config c=(Config)api.ops("",0).get("config");
        Item item=c.site().items().get(6);
        Question first=item.questions().get(0);
        item.questions().set(0,new Question(first.q(),first.a(),first.b(),first.w(),first.axis(),null));
        item.questions().set(1,new Question("我会如何选择？","记录线索","自由联想",1,"SN",null));
        String old=new com.google.gson.Gson().toJson(c.site());
        db.update("update qx_config set payload=? where id=1",old);
        var questions=api.catalog().site().items().get(6).questions();
        assertEquals(first.statement(),questions.get(0).statement());
        assertTrue(questions.get(1).statement().contains("记录线索"));
        assertEquals(old,db.queryForObject("select payload from qx_config where id=1",String.class));
        assertTrue(Personality.valid(((Config)api.ops("",0).get("config")).site().items().get(6)));
    }
    @Test void validateTypesAndExistingConfig(){
        Config c=(Config)api.ops("",0).get("config");
        Item item=c.site().items().remove(6);
        api.save(c);
        c=(Config)api.ops("",0).get("config");
        assertEquals(item,c.site().items().get(6));
        Config current=c;
        item=current.site().items().get(6);
        Question first=item.questions().get(0);
        item.questions().set(0,new Question(first.q(),first.a(),first.b(),first.w(),first.axis(),"  "));
        assertThrows(Exception.class,()->api.save(current));
        item.questions().set(0,first);
        var q=item.questions().set(0,item.questions().get(1));
        assertThrows(Exception.class,()->api.save(current));
        item.questions().set(0,q);
        item.results().set(0,item.results().get(1));
        assertThrows(Exception.class,()->api.save(current));
    }
    @Test void privacy(){
        assertNull(api.catalog().site().items().get(0).results());
        order(3);String n=order(1);
        assertThrows(Exception.class,()->api.pay("b".repeat(64),n));
        assertTrue(api.history("b".repeat(64)).isEmpty());
        assertThrows(Exception.class,()->api.submit(key,new Submission(1,0,List.of(2,2,2),"")));
        assertFalse(api.notifyPayment(new HttpHeaders(),new byte[0]).getStatusCode().is2xxSuccessful());
    }
    @Test void settle(){
        String n=order(1);var t=tx(n);t.getAmount().setTotal(1);
        assertThrows(Exception.class,()->api.settle(t));t.getAmount().setTotal(990);
        t.setMchid("other");assertThrows(Exception.class,()->api.settle(t));t.setMchid("ours");
        assertFalse(api.history(key).get(0).containsKey("detail"));
        api.settle(t);api.settle(t);
        assertTrue(api.history(key).get(0).containsKey("detail"));
        var second=tx(order(1));assertThrows(Exception.class,()->api.settle(second));
    }
    @Test void polling(){
        String n=order(1);gateway.tx=tx(n);
        assertEquals("test:"+n,api.pay(key,n).get("url"));
        assertEquals("PAID",api.status(key,n).get("state"));
        assertTrue(api.status(key,n).containsKey("detail"));
    }
    @Test void settings(){
        api.visit(key,"test");api.visit(key,"test");order(1);
        var m=api.ops("",0);assertEquals(1,m.get("visits"));
        Config c=(Config)m.get("config");api.save(c);
        assertThrows(Exception.class,()->api.save(c));assertEquals(1,api.catalog().rev());
    }
    @Test void priceHistory(){
        String n=order(1);
        Config c=(Config)api.ops("",0).get("config");
        Item t=c.site().items().get(0);
        c.site().items().set(0,new Item(t.id(),t.title(),t.cat(),t.desc(),new java.math.BigDecimal("23.45"),
            true,t.dimension(),t.questions(),t.results(),t.buyUrl(),t.scoring()));
        api.save(c);
        assertThrows(Exception.class,()->order(1));
        assertEquals(990,api.status(key,n).get("cents"));
        assertEquals(2345,api.submit(key,new Submission(1,1,List.of(1,1,0),"new")).get("cents"));
        api.settle(tx(n));assertEquals("PAID",api.status(key,n).get("state"));
    }
    String make(){
        return ((List<String>)api.issue(new Issue(1,1,30,0)).get("codes")).get(0);
    }
    boolean use(String n,String code){return api.redeem(key,n,new Voucher(code)).containsKey("detail");}
    @Test void redemption(){
        String c=make(),n=order(1);
        assertFalse(use(order(2),c));
        assertThrows(Exception.class,()->api.redeem("b".repeat(64),n,new Voucher(c)));
        assertTrue(use(n,c.toLowerCase().replace("-"," ")));
        assertTrue(use(n,c));assertFalse(use(order(1),c));
        assertEquals("REDEEMED",api.pay(key,n).get("state"));
        assertEquals(1,api.vouchers("","USED",0).get("total"));
        assertEquals(0,((Number)((Map)api.ops("",0).get("sales")).get("qty")).intValue());
    }
    @Test void copyLinksAndLegacyAliases() throws Exception {
        var issued=api.issue(new Issue(1,500,30,0));
        var codes=(List<String>)issued.get("codes");
        assertEquals(500,new HashSet<>(codes).size());
        var reopened=new QxController(db,gateway,"only-for-automated-tests");
        String raw=codes.get(0).replace("-","");
        var ref=new Disable((String)issued.get("batch"),ClaimLinks.digest(raw));
        assertEquals(Map.of("token",raw.substring(2),"alternate",false,"ready",true),reopened.voucherLink(ref));
        String legacy="QX"+"A".repeat(14)+raw.substring(16);
        String digest=ClaimLinks.digest(legacy);
        db.update("insert into qx_voucher(digest,suffix,batch_id,item_id,title,cents,created,expires) values (?,?,?,?,?,?,?,?)",
            digest,legacy.substring(16),"a".repeat(16),1,"old",990,0L,System.currentTimeMillis()+600000L);
        var old=new Disable("a".repeat(16),digest);
        var recovered=api.voucherLink(old);
        assertEquals(true,recovered.get("alternate"));
        String alias=(String)recovered.get("token");
        assertEquals(alias,reopened.voucherLink(old).get("token"));
        assertEquals("READY",api.claimInfo(key,new Voucher(alias)).get("status"));
        assertEquals("READY",api.claimInfo(key,new Voucher(legacy.substring(2))).get("status"));
        assertFalse(use(order(2),"QX"+alias));
        assertTrue(use(order(1),"QX"+alias));
        assertFalse(use(order(1),legacy));
        assertEquals("MINE",api.claimInfo(key,new Voucher(legacy.substring(2))).get("status"));
        assertEquals("USED",api.claimInfo("b".repeat(64),new Voucher(alias)).get("status"));
        assertEquals(false,api.voucherLink(old).get("ready"));
        assertTrue(use(order(1),raw));
    }
    @Test void disableAndExpire(){
        String n=order(1),c=make();
        var row=(Map)((List)api.vouchers("","READY",0).get("rows")).get(0);
        assertEquals(1,api.disable(new Disable((String)row.get("batch_id"),(String)row.get("digest"))).get("changed"));
        assertFalse(use(n,c));
        String e=make();db.update("update qx_voucher set expires=0 where disabled is null");
        assertFalse(use(n,e));
        var group=api.issue(new Issue(1,5,1,0));
        assertEquals(5,api.disable(new Disable((String)group.get("batch"),"")).get("changed"));
        assertThrows(Exception.class,()->api.issue(new Issue(3,1,1,0)));
        assertThrows(Exception.class,()->api.issue(new Issue(1,501,1,0)));
        api.pay(key,n);assertThrows(Exception.class,()->use(n,make()));
    }
    @Test void simultaneous() throws Exception {
        String c=make(),a=order(1),b=order(1);
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try{
            var x=pool.submit(()->use(a,c));var y=pool.submit(()->use(b,c));
            assertNotEquals(x.get(),y.get());
            assertEquals(1,api.vouchers("","USED",0).get("total"));
        }finally{pool.shutdownNow();}
    }
    @Test void claimPreviewAndPrivacy(){
        String c=make(),n=order(1);
        Voucher token=new Voucher(c.replace("-","").substring(2));
        for(int i=0;i<3;i++)assertEquals("READY",api.claimInfo(key,token).get("status"));
        assertEquals(1,api.vouchers("","READY",0).get("total"));
        assertTrue(use(n,c));
        assertEquals("MINE",api.claimInfo(key,token).get("status"));
        assertEquals(Map.of("status","USED"),api.claimInfo("b".repeat(64),token));
        assertEquals("INVALID",api.claimInfo(key,new Voucher("bad")).get("status"));
    }
}
