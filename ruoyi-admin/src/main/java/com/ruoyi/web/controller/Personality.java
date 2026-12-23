package com.ruoyi.web.controller;

import java.util.*;
import com.ruoyi.web.controller.QxController.*;

final class Personality {
    private static final List<String> AXES = List.of("EI", "SN", "TF", "JP");
    private static final int PER_AXIS = 7;
    private static final int MIDPOINT = 3;
    private static final int MAX_SCORE = PER_AXIS * MIDPOINT;

    static boolean valid(Item item) {
        if (item.questions().size() != PER_AXIS * AXES.size() || item.results().size() != 16) return false;
        if (item.questions().stream().anyMatch(q -> q.statement() == null || q.statement().isBlank())) return false;
        for (String axis : AXES) {
            long count = item.questions().stream()
                .filter(q -> axis.equals(q.axis()) && Math.abs(q.w()) == 1).count();
            if (count != PER_AXIS) return false;
        }
        Set<String> types = new HashSet<>();
        for (Result r : item.results()) {
            if (r.type() == null || !r.type().matches("[EI][SN][TF][JP]") || !types.add(r.type())) return false;
        }
        return true;
    }

    // 0 = strongly agree, 3 = neutral, 6 = strongly disagree.
    static Map<String,Integer> ratings(Item item,List<Integer> answers){
        Map<String,Integer> scores=new LinkedHashMap<>();
        for(String axis:AXES)scores.put(axis,0);
        for(int i=0;i<answers.size();i++){
            Question q=item.questions().get(i);
            scores.merge(q.axis(),(MIDPOINT-answers.get(i))*q.w(),Integer::sum);
        }
        return scores;
    }

    private static final Map<String,List<String>> FOLLOW_UPS=Map.of(
        "EI",List.of("结束一天的工作后，哪种方式更能帮你放松？","和熟悉的人聊聊今天的经历","独自待一会儿，享受安静"),
        "SN",List.of("初次了解一个新领域时，你更想先看到什么？","具体的例子和实际应用","整体概念和未来的可能性"),
        "TF",List.of("团队需要做取舍，两种方案各有优势。你更看重什么？","比较各项成本和收益后的结论","方案对成员感受和需求的影响"),
        "JP",List.of("明天有半天自由时间，你更倾向于怎样安排？","今晚先定好要做的事","明天再根据情况决定")
    );
    static List<List<String>> followUps(Map<String,Integer> scores){
        return AXES.stream().filter(axis->scores.get(axis)==0).map(FOLLOW_UPS::get).toList();
    }

    static Result graded(Item item,Map<String,Integer> scores,List<Integer> extra,Map<String,Object> snapshot){
        Map<String,Integer> votes=new LinkedHashMap<>();
        StringBuilder code=new StringBuilder();
        int next=0;
        for(String axis:AXES){
            int score=scores.get(axis);
            // Preserve an exact 50/50 split when a follow-up decides only the letter.
            votes.put(axis,MAX_SCORE+score);
            code.append(axis.charAt(score==0?extra.get(next++):(score>0?0:1)));
        }
        String type=code.toString();
        snapshot.put("type",type);
        snapshot.put("votes",votes);
        snapshot.put("perAxis",2*MAX_SCORE);
        snapshot.put("scale","likert7");
        return item.results().stream().filter(r->type.equals(r.type())).findFirst().orElseThrow();
    }

    static Result score(Item item, List<Integer> answers, Map<String,Object> snapshot) {
        // Positive: A selects the first letter, B the second. Reverse keys swap them.
        Map<String,Integer> votes = new LinkedHashMap<>();
        for (String axis : AXES) votes.put(axis, 0);
        for (int i = 0; i < answers.size(); i++) {
            Question q = item.questions().get(i);
            if ((answers.get(i) == 0) == (q.w() > 0)) votes.merge(q.axis(), 1, Integer::sum);
        }
        StringBuilder code = new StringBuilder();
        for (String axis : AXES) code.append(axis.charAt(votes.get(axis) > PER_AXIS / 2 ? 0 : 1));
        String type = code.toString();
        snapshot.put("type", type);
        snapshot.put("votes", votes);
        snapshot.put("perAxis", PER_AXIS);
        return item.results().stream().filter(r -> type.equals(r.type())).findFirst().orElseThrow();
    }
}
