package com.ruoyi.web.controller;

import com.google.gson.Gson;
import java.math.BigDecimal;
import java.util.*;
import com.ruoyi.web.controller.QxController.*;

final class Hot50 {
    static final BigDecimal PRICE=BigDecimal.ZERO;
    private static final Gson JSON=new Gson();
    private final Map<Integer,Item> templates=new LinkedHashMap<>();

    Hot50(String raw){
        for(Item t:JSON.fromJson(raw,Item[].class)) templates.put(t.id(),t);
        if(templates.size()!=44)throw new IllegalStateException("Invalid Hot50 catalog");
    }
    // Merge older published configurations without replacing custom titles or shop URLs.
    void merge(List<Item> items){
        Set<Integer> seen=new HashSet<>();
        items.replaceAll(t->{
            Item base=templates.get(t.id());
            if(base==null)return t;
            if(!base.scoring().equals(t.scoring()))throw new IllegalStateException("Quiz ID conflict "+t.id());
            seen.add(t.id());
            List<Question> qs=t.questions();
            return new Item(t.id(),t.title(),t.cat(),t.desc(),PRICE,t.live(),t.dimension(),qs,t.results(),
                t.buyUrl(),t.scoring(),t.appearance(),t.intro());
        });
        for(Item t:templates.values())if(!seen.contains(t.id()))items.add(new Item(t.id(),t.title(),t.cat(),t.desc(),PRICE,t.live(),t.dimension(),
            new ArrayList<>(t.questions()),new ArrayList<>(t.results()),t.buyUrl(),t.scoring()));
    }
    boolean valid(Item t){
        Item base=templates.get(t.id());
        if(base==null)return !t.pick();
        if(t.price().compareTo(PRICE)!=0||!base.scoring().equals(t.scoring()))return false;
        return base.dimension().equals(t.dimension())&&base.questions().equals(t.questions())
            &&t.results().size()==base.results().size();
    }
    static Result score(Item t,List<Integer> a,Map<String,Object> snapshot){
        String mode=t.dimension();
        List<Map<String,Object>> rows=new ArrayList<>();
        String title,desc;
        if(mode.equals("profile")){
            int[] sum=new int[t.results().size()],count=new int[sum.length];
            for(int i=0;i<a.size();i++){
                int axis=Integer.parseInt(t.questions().get(i).axis());
                if(a.get(i)>4)throw new IllegalArgumentException();
                sum[axis]+=a.get(i);count[axis]++;
            }
            for(int i=0;i<sum.length;i++){
                Result r=t.results().get(i);
                rows.add(Map.of("label",r.name(),"score",(int)Math.round(25.0*sum[i]/count[i]),"info",r.detail()));
            }
            rows.sort(Comparator.comparingInt(m->-(int)m.get("score")));
            int top=(int)rows.get(0).get("score");
            var winners=rows.stream().filter(r->(int)r.get("score")==top).map(r->r.get("label").toString()).toList();
            title=top<50?"暂时没有明显倾向":winners.size()>2?"多种倾向并列":String.join(" · ",winners);
            desc="每项按对应题目的平均符合程度计分，百分比不代表人群排名。可以结合不同场合回顾自己的选择。";
            if(t.id()==5001){title="我的心动观察";desc="只有你能定义自己的性取向。下面是不同感受的自述程度，不能用来判定身份。";}
        }else if(mode.equals("words")){
            int hits=0;
            for(int i=0;i<a.size();i++){
                Question q=t.questions().get(i);
                String[] opts=JSON.fromJson(q.statement(),String[].class);
                int correct=Integer.parseInt(q.axis()),choice=a.get(i);
                if(choice>=opts.length)throw new IllegalArgumentException();
                if(choice==correct)hits++;
                rows.add(Map.of("label",q.q(),"pass",choice==correct,"info","你的选择："+opts[choice]+"　正确答案："+opts[correct]));
            }
            title=hits+" / "+a.size()+" 题正确";
            desc="下面可以逐题核对答案。结果仅反映本次练习表现。";
        }else{
            int max=switch(mode){
                case "reaction","time" -> 3600000;
                case "tap","aim" -> 10000;
                case "type" -> 100;
                default -> 1;
            };
            if(a.stream().anyMatch(x->x>max||(mode.equals("aim")&&x==0)))throw new IllegalArgumentException();
            int sum=a.stream().mapToInt(Integer::intValue).sum();
            double avg=(double)sum/a.size();
            title=switch(mode){
                case "reaction" -> Math.round(avg)+" 毫秒";
                case "time" -> "平均误差 "+Math.round(avg)+" 毫秒";
                case "aim" -> Math.round(100/avg)+"% 命中率";
                case "tap" -> String.format(Locale.ROOT,"%.1f 次/秒",avg/5);
                case "type" -> "平均位置准确率 "+Math.round(avg)+"%";
                default -> sum+" / "+a.size()+" 轮正确";
            };
            desc="根据本次设备记录计算，仅供练习。屏幕、输入方式和设备延迟都可能影响结果。";
            for(int i=0;i<a.size();i++){
                int v=a.get(i);
                String info=switch(mode){
                    case "reaction" -> v+" 毫秒";
                    case "time" -> "误差 "+v+" 毫秒";
                    case "aim" -> "点击 "+v+" 次命中";
                    case "tap" -> "5 秒内 "+v+" 次";
                    case "type" -> "位置准确率 "+v+"%";
                    default -> v==1?"正确":"未答对";
                };
                rows.add(Map.of("label","第 "+(i+1)+" 轮","info",info));
            }
        }
        snapshot.put("picks",rows);
        return new Result(title,desc,desc,null);
    }
}
