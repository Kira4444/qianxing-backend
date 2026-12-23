package com.ruoyi.web.controller;

import java.util.*;
import com.ruoyi.web.controller.QxController.*;

/** Three equally weighted statements per motive. Break ties only at the two report positions. */
final class Soul {
    static final int ID=10;
    private static final Map<String,String> SCENES = Map.ofEntries(
        Map.entry("01","在湖畔的小屋过一段安稳简单的日子"),
        Map.entry("02","坐上慢车，沿途遇到喜欢的地方就下车"),
        Map.entry("03","跟随研究员，弄懂一个困扰自己很久的问题"),
        Map.entry("04","为一场曾经不敢报名的比赛认真训练"),
        Map.entry("05","和伙伴一起推动改变一条不合理的规定"),
        Map.entry("06","把一处渐渐荒废的空间变成街区的新去处"),
        Map.entry("07","加入一个可以自在做自己的小团体"),
        Map.entry("08","和重要的人单独相处，聊聊彼此的心事"),
        Map.entry("09","即兴安排几场充满笑声的小游戏"),
        Map.entry("10","陪一个正经历低谷的人走过这段日子"),
        Map.entry("11","把脑海里反复出现的画面做成一本绘本"),
        Map.entry("12","负责一次活动，从分工到进度都由自己统筹")
    );

    static boolean valid(Item item) {
        if(!item.soul() || item.id()!=ID || item.questions().size()!=36 || item.results().size()!=12)return false;
        Set<String> types=new HashSet<>(), statements=new HashSet<>();
        for(Result r:item.results())if(!types.add(r.type()))return false;
        if(!types.equals(SCENES.keySet()))return false;
        Map<String,Integer> counts=new HashMap<>();
        for(Question q:item.questions()){
            if(!types.contains(q.axis()) || Math.abs(q.w())!=1 || q.statement()==null ||
                q.statement().isBlank() || !statements.add(q.statement().strip()))return false;
            counts.merge(q.axis(),1,Integer::sum);
        }
        return counts.size()==12 && counts.values().stream().allMatch(n->n==3);
    }

    private final Map<String,Integer> points=new HashMap<>();
    private final List<Result> sorted;
    private final List<Result> tied;
    private final boolean firstTied;

    Soul(Item item,List<Integer> answers){
        for(int i=0;i<answers.size();i++){
            Question q=item.questions().get(i);
            points.merge(q.axis(),3+(3-answers.get(i))*q.w(),Integer::sum);
        }
        sorted=item.results().stream().sorted(Comparator.comparingInt(this::score).reversed()
            .thenComparing(Result::type)).toList();
        int cutoff=score(sorted.get(1));
        firstTied=score(sorted.get(0))==cutoff;
        tied=sorted.stream().filter(r->score(r)==cutoff).toList();
    }

    private int score(Result r){return points.get(r.type());}

    List<List<String>> followUps(){
        if(tied.size()==1)return List.of();
        List<List<String>> prompts=new ArrayList<>();
        prompts.add(prompt("如果突然多了一个月的假期，以下哪段经历最吸引你？"));
        if(firstTied && tied.size()>2)prompts.add(prompt("假期还能留出一周，你想再尝试哪一件不同的事？"));
        return prompts;
    }

    private List<String> prompt(String title){
        List<String> row=new ArrayList<>();
        row.add(title);
        for(Result r:tied)row.add(SCENES.get(r.type()));
        return row;
    }

    boolean accepts(List<Integer> selections){
        return selections.size()==followUps().size() && selections.stream().allMatch(i->i!=null&&i>=0&&i<tied.size())
            && new HashSet<>(selections).size()==selections.size();
    }

    Result resolve(List<Integer> selections,Map<String,Object> snapshot){
        Result primary=firstTied?tied.get(selections.get(0)):sorted.get(0);
        Result second;
        if(tied.size()==1)second=sorted.get(1);
        else if(!firstTied)second=tied.get(selections.get(0));
        else if(tied.size()==2)second=tied.get(1-selections.get(0));
        else second=tied.get(selections.get(1));
        Set<Result> order=new LinkedHashSet<>(List.of(primary,second));
        order.addAll(sorted);
        snapshot.put("soul",primary.type());
        snapshot.put("secondary",second.type());
        snapshot.put("secondaryName",second.name());
        snapshot.put("secondaryPreview",second.preview());
        String[] firstSection=second.detail().split("\\R\\s*\\R",2)[0].split("\\R",2);
        snapshot.put("secondaryCore",firstSection.length==2?firstSection[1]:second.preview());
        snapshot.put("ranks",order.stream().map(r->Map.of("id",r.type(),"name",r.name(),
            "score",Math.round(100.0*score(r)/18))).toList());
        return primary;
    }
}
