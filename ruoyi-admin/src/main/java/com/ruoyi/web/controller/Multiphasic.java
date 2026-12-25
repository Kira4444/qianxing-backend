package com.ruoyi.web.controller;

import java.util.*;
import com.ruoyi.web.controller.QxController.*;

final class Multiphasic {
    static final int ID = 11;

    // Admins can edit copy, but question keys and report order must stay paired.
    static boolean valid(Item item, Item template) {
        if (item.questions().size()!=48 || item.results().size()!=11) return false;
        for (int i=0;i<48;i++) {
            Question q=item.questions().get(i), key=template.questions().get(i);
            if (!key.axis().equals(q.axis()) || key.w()!=q.w()) return false;
        }
        for (int i=0;i<11;i++)
            if (!Integer.toString(i).equals(item.results().get(i).type())) return false;
        return true;
    }

    static Result score(Item item, List<Integer> answers, boolean multi7, Map<String,Object> snapshot) {
        Map<String,Integer> scores=new LinkedHashMap<>();
        Map<String,Integer> first=new HashMap<>();
        int distance=0;
        for (int i=0;i<answers.size();i++) {
            Question q=item.questions().get(i);
            // Legacy binary submissions used 0 for agreement and 1 for disagreement.
            int answer=multi7?answers.get(i):6*(1-answers.get(i));
            int points=q.w()>0?answer:6-answer;
            if (q.axis().startsWith("check")) {
                distance+=Math.abs(first.get(q.axis().substring(5))-points);
            } else {
                first.putIfAbsent(q.axis(),points);
                scores.merge(q.axis(),points,Integer::sum);
            }
        }
        // Four items per trait and four consistency pairs, each spanning six steps.
        scores.replaceAll((axis,sum)->(int)Math.round(sum*100.0/24));
        int agreement=(int)Math.round((24-distance)*100.0/24);
        snapshot.put("score",agreement);
        snapshot.put("dimensions",scores);
        List<Result> ranked=new ArrayList<>(item.results());
        ranked.sort(Comparator.comparingInt((Result r)->scores.get(r.type())).reversed());
        StringBuilder detail=new StringBuilder("作答一致性 ").append(agreement)
            .append("% · 根据 4 组相似问题的回答差距计算。不同情境也会影响选择。\n\n以下按符合程度排列，每项含 4 题，每题占 25%。百分比仅表示本次回答与该倾向的吻合程度，不代表人群排名或患病概率。");
        for (Result r:ranked) {
            int value=scores.get(r.type());
            detail.append("\n\n").append(r.name()).append(" · ").append(value).append("%\n");
            if (value==50) detail.append("本次得分处于中间位置。回想一下，哪些情境会让你在「")
                .append(r.name()).append("」这一项上做出不同选择？");
            else detail.append(value>50?r.detail():r.preview());
        }
        detail.append("\n\n两项气质认同彼此独立，不能推断性别或性取向。千星原创问卷并非官方 MMPI，未经临床验证，仅供自我观察，不用于诊断。");
        return new Result("你的多相人格画像","先看看哪些描述与你的日常经验相符。分数高低没有优劣之分。",detail.toString(),null);
    }
}
