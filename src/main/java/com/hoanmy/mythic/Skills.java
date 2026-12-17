package com.hoanmy.mythic;
import java.util.*;
public class Skills {
    public record Skill(String name, String type, float dmg, double range, String flags) {}
    public record Weapon(float r, float g, float b, List<Skill> skills) {}
    public static final int[] COOLDOWN = {5, 9, 14, 22, 60};
    public static final Map<String, Weapon> ALL = new LinkedHashMap<>();
    private static void add(String id, float r, float g, float b, String... defs) {
        List<Skill> list = new ArrayList<>();
        for (String d : defs) {
            String[] p = d.split(";");
            String[] a = p[1].split(" ", 4);
            list.add(new Skill(p[0], a[0], Float.parseFloat(a[1]), Double.parseDouble(a[2]), a.length > 3 ? a[3] : ""));
        }
        ALL.put(id, new Weapon(r, g, b, list));
    }
    static {
        add("excalibur", 1f, .85f, .3f,
            "Thánh Quang Trảm;WAVE 12 12",
            "Vỏ Kiếm Avalon;GUARD 0 0 heal",
            "Lời Thề Vua;BUFF 0 10 str team",
            "Bước Hồ Thiêng;DASH 4 8 glow",
            "EXCALIBUR;WAVE 30 30 big");
        add("mjolnir", .3f, .7f, 1f,
            "Ném Búa;WAVE 10 16 zap back",
            "Sét Giáng;STRIKE 12 20 zap",
            "Xoay Lốc;NOVA 8 5 pull",
            "Bay Thần Sấm;LEAP 14 6",
            "Ragnarök;ZONE 7 15 zap 160");
        add("creationsplitter", 1f, .3f, .6f,
            "Xé Không;DELAY 14 12",
            "Lửa Sáng Thế;NOVA 10 5 fire",
            "Tách Đất;NOVA 9 7 knock",
            "Tái Tạo;HEAL 0 0 repair",
            "Phân Tách Vạn Vật;WAVE 45 25 big pierce");
        add("requiem_of_hell", .1f, .9f, .4f,
            "Liềm Địa Ngục;NOVA 10 5",
            "Xiềng Vực Sâu;NOVA 4 9 pull slow",
            "Gọi Vong Hồn;ZONE 4 8 seek 120",
            "Cổng Địa Ngục;BLINK 0 16",
            "Khúc Cầu Hồn;ZONE 5 12 drain 160");
        add("dainsleif", .8f, .05f, .05f,
            "Khát Máu;BUFF 0 0 vamp",
            "Vết Thương Bất Trị;WAVE 8 8 noheal",
            "Cuồng Chiến;BUFF 0 0 berserk",
            "Trảm Huyết;WAVE 14 14",
            "Lời Nguyền Dáinsleif;BUFF 0 0 sacrifice");
        add("edgeoftheastralplane", .6f, .3f, 1f,
            "Dịch Chuyển Tinh Giới;BACKSTAB 8 16",
            "Khe Nứt;ZONE 3 5 pull 100",
            "Lưỡi Ảo Ảnh;WAVE 10 16 triple",
            "Pha Hư Vô;BUFF 0 0 phase",
            "Vạn Giới Sụp Đổ;ZONE 6 10 pull 120 finale");
        add("dragonslayingblade", 1f, .45f, .05f,
            "Nanh Diệt Long;BUFF 0 0 bossbane",
            "Phá Vảy;NOVA 8 4 weak",
            "Nhảy Săn Rồng;LEAP 16 5",
            "Máu Rồng;BUFF 0 0 dragonblood",
            "Long Sát Trảm;WAVE 32 20 fire big");
        add("soul_devourer", .9f, .1f, .3f,
            "Nuốt Hồn;BUFF 0 0 soulmark",
            "Lưỡi Đói;NOVA 9 5 drain",
            "Khiên Hồn;GUARD 0 0",
            "Săn Hồn;ZONE 5 16 seek 100",
            "Đại Tiệc;FEAST 8 10");
        add("divineaxerhitta", 1f, .75f, .1f,
            "Mặt Trời Mọc;BUFF 0 0 sunrise",
            "Rìu Nhật;WAVE 14 12 fire",
            "Kiêu Hãnh;BUFF 0 0 pride",
            "Ném Nhật Luân;WAVE 12 16 fire back",
            "Chính Ngọ;DELAY 36 15 fire");
        add("yoru", .05f, .35f, .15f,
            "Hắc Trảm;WAVE 18 25",
            "Haki;WAVE 16 8 weak",
            "Đỡ Vạn Kiếm;GUARD 0 0 reflect",
            "Mắt Diều Hâu;NOVA 0 30 glow",
            "Trảm Sơn;WAVE 40 16 big");
        add("mythicblade", 1f, .2f, .7f,
            "Liên Trảm Thần Thoại;MULTI 5 6",
            "Ngọn Lửa Huyền;NOVA 10 5 fire",
            "Lướt Ánh Sáng;DASH 10 12",
            "Kiếm Trận;ZONE 4 4 orbit 160",
            "Thiên Kiếm Giáng;DELAY 34 8 knock");
        add("chrono_blade", .2f, .9f, .9f,
            "Chậm Thời Gian;NOVA 0 8 slow",
            "Tua Ngược;REWIND 0 0",
            "Tàn Ảnh;BUFF 0 0 echo",
            "Gia Tốc;BUFF 0 0 haste",
            "Dừng Thời Gian;NOVA 0 12 freeze");
    }
}