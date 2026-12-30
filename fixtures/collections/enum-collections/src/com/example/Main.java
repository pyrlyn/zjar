package com.example;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** EnumSet and EnumMap. */
public class Main {
    enum Day { MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY }

    enum Sign {
        PLUS {
            int of(int value) {
                return value;
            }
        },
        MINUS {
            int of(int value) {
                return -value;
            }
        };

        abstract int of(int value);
    }

    enum Nothing { }

    /** More than fit in one word. */
    enum Many {
        M0, M1, M2, M3, M4, M5, M6, M7, M8, M9, M10, M11,
        M12, M13, M14, M15, M16, M17, M18, M19, M20, M21, M22, M23,
        M24, M25, M26, M27, M28, M29, M30, M31, M32, M33, M34, M35,
        M36, M37, M38, M39, M40, M41, M42, M43, M44, M45, M46, M47,
        M48, M49, M50, M51, M52, M53, M54, M55, M56, M57, M58, M59,
        M60, M61, M62, M63, M64, M65, M66, M67, M68, M69, M70, M71,
        M72, M73, M74, M75, M76, M77, M78, M79, M80, M81, M82, M83,
        M84, M85, M86, M87, M88, M89, M90, M91, M92, M93, M94, M95,
        M96, M97, M98, M99, M100, M101, M102, M103, M104, M105, M106, M107,
        M108, M109, M110, M111, M112, M113, M114, M115, M116, M117, M118, M119,
        M120, M121, M122, M123, M124, M125, M126, M127, M128, M129
    }

    private static void message(Runnable what) {
        try {
            what.run();
            System.out.println("nothing");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    private static void sets() {
        EnumSet<Day> weekend = EnumSet.of(Day.SUNDAY, Day.SATURDAY);
        EnumSet<Day> work = EnumSet.complementOf(weekend);
        System.out.println(weekend + " " + work + " " + EnumSet.noneOf(Day.class) + " " + EnumSet.allOf(Day.class).size() + " " + EnumSet.range(Day.TUESDAY, Day.THURSDAY));
        System.out.println(EnumSet.of(Day.FRIDAY) + " " + EnumSet.of(Day.FRIDAY, Day.MONDAY, Day.FRIDAY) + " " + EnumSet.of(Day.FRIDAY, Day.MONDAY, Day.SUNDAY, Day.TUESDAY) + " " + EnumSet.of(Day.FRIDAY, Day.MONDAY, Day.SUNDAY, Day.TUESDAY, Day.WEDNESDAY) + " " + EnumSet.of(Day.FRIDAY, Day.MONDAY, Day.SUNDAY, Day.TUESDAY, Day.WEDNESDAY, Day.THURSDAY));
        System.out.println(weekend.contains(Day.MONDAY) + " " + weekend.contains(Day.SUNDAY) + " " + weekend.contains(null) + " " + weekend.contains(Sign.PLUS) + " " + weekend.add(Day.SUNDAY) + " " + weekend.add(Day.MONDAY) + " " + weekend.remove(Day.MONDAY) + " " + weekend.remove(Day.MONDAY) + " " + weekend.remove("x") + " " + weekend.isEmpty());
        System.out.println(work.containsAll(weekend) + " " + work.addAll(weekend) + " " + work.addAll(weekend) + " " + work.containsAll(weekend) + " " + work.removeAll(EnumSet.range(Day.MONDAY, Day.TUESDAY)) + " " + work.retainAll(List.of(Day.SUNDAY, Day.WEDNESDAY, Day.MONDAY)) + " " + work);
        System.out.println(work.equals(Set.of(Day.SUNDAY, Day.WEDNESDAY)) + " " + work.equals(EnumSet.of(Day.SUNDAY, Day.WEDNESDAY)) + " " + work.equals(weekend) + " " + EnumSet.noneOf(Day.class).equals(EnumSet.noneOf(Sign.class)) + " " + work.equals(EnumSet.of(Sign.PLUS)));
        for (Iterator<Day> it = work.iterator(); it.hasNext(); ) {
            Day day = it.next();
            // The iterator does not mind.
            work.add(Day.FRIDAY);
            if (day == Day.SUNDAY) it.remove();
        }
        System.out.println(work + " " + EnumSet.copyOf(List.of(Day.SUNDAY, Day.MONDAY)) + " " + EnumSet.copyOf((Collection<Day>) work) + " " + EnumSet.copyOf(work).equals(work) + " " + EnumSet.allOf(Nothing.class) + " " + EnumSet.complementOf(EnumSet.noneOf(Nothing.class)).size());
        int sum = 0;
        for (Sign sign : EnumSet.allOf(Sign.class)) sum += sign.of(10 + sign.ordinal());
        System.out.println(sum + " " + EnumSet.of(Sign.MINUS));
        message(() -> weekend.add(null));
        message(() -> EnumSet.of((Day) null));
        message(() -> EnumSet.range(Day.SUNDAY, Day.MONDAY));
        message(() -> EnumSet.copyOf(new ArrayList<Day>()));
        message(() -> weekend.iterator().remove());
        message(() -> EnumSet.noneOf(Nothing.class).iterator().next());
        message(() -> other(weekend).add(Sign.PLUS));
        message(() -> other(weekend).addAll(EnumSet.of(Sign.PLUS)));
        message(() -> EnumSet.noneOf(null));
        EnumSet<Many> many = EnumSet.range(Many.M60, Many.M70);
        many.add(Many.M129);
        many.remove(Many.M64);
        System.out.println(many + " " + many.size() + " " + EnumSet.complementOf(many).size() + " " + EnumSet.allOf(Many.class).containsAll(many) + " " + many.contains(Many.M1) + " " + many.contains(Many.M65));
    }

    @SuppressWarnings("unchecked")
    private static <T> Collection<T> other(Collection<?> set) {
        return (Collection<T>) set;
    }

    private static void maps() {
        EnumMap<Day, Integer> hours = new EnumMap<>(Day.class);
        System.out.println(hours + " " + hours.put(Day.FRIDAY, 6) + " " + hours.put(Day.MONDAY, 8) + " " + hours.put(Day.FRIDAY, 5) + " " + hours.put(Day.SUNDAY, null) + " " + hours + " " + hours.size());
        System.out.println(hours.get(Day.SUNDAY) + " " + hours.containsKey(Day.SUNDAY) + " " + hours.containsKey(Day.TUESDAY) + " " + hours.get(null) + " " + hours.get("x") + " " + hours.containsValue(null) + " " + hours.containsValue(5) + " " + hours.containsValue(6) + " " + hours.remove(Day.SUNDAY) + " " + hours.remove(null) + " " + hours.size());
        System.out.println(hours.keySet() + " " + hours.values() + " " + hours.entrySet() + " " + hours.equals(Map.of(Day.MONDAY, 8, Day.FRIDAY, 5)) + " " + new HashMap<>(hours).equals(hours) + " " + new EnumMap<>(hours).equals(hours) + " " + new EnumMap<>(Map.of(Day.SUNDAY, 1)));
        hours.merge(Day.MONDAY, 1, Integer::sum);
        hours.computeIfAbsent(Day.TUESDAY, day -> day.ordinal());
        hours.replaceAll((day, value) -> value * 2);
        System.out.println(hours + " " + hours.getOrDefault(Day.SUNDAY, -1));
        Map.Entry<Day, Integer> removed = null;
        for (Iterator<Map.Entry<Day, Integer>> it = hours.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Day, Integer> entry = it.next();
            System.out.print(entry + " " + entry.setValue(entry.getValue() + 1) + " " + entry.getKey() + " " + entry.equals(new AbstractMap.SimpleEntry<>(entry.getKey(), entry.getValue())) + "; ");
            if (entry.getKey() == Day.TUESDAY) {
                it.remove();
                removed = entry;
            }
        }
        System.out.println(hours);
        Map.Entry<Day, Integer> gone = removed;
        message(() -> gone.getKey());
        message(() -> gone.getValue());
        message(() -> gone.setValue(1));
        System.out.println(gone.equals(gone) + " " + gone.equals(Map.entry(Day.TUESDAY, 1)) + " " + hours.keySet().remove(Day.MONDAY) + " " + hours.values().remove(11) + " " + hours.isEmpty() + " " + hours.entrySet().remove(Map.entry(Day.SUNDAY, 1)));
        message(() -> hours.put(null, 1));
        message(() -> new EnumMap<Day, Integer>(new HashMap<Day, Integer>()));
        message(() -> new EnumMap<Day, Integer>((Class<Day>) null));
        message(() -> Main.<Object>raw(hours).put(Sign.PLUS, 1));
        message(() -> hours.keySet().iterator().next());
        message(() -> hours.keySet().iterator().remove());
        Map<Sign, List<Integer>> bySign = new EnumMap<>(Sign.class);
        for (int value : new int[] {3, -4, 5}) bySign.computeIfAbsent(value < 0 ? Sign.MINUS : Sign.PLUS, sign -> new ArrayList<>()).add(value);
        System.out.println(bySign);
    }

    @SuppressWarnings("unchecked")
    private static <K> Map<K, Integer> raw(Map<?, Integer> map) {
        return (Map<K, Integer>) map;
    }

    /** An EnumSet and an EnumMap against what they have to be equal to. */
    private static void random() {
        Random random = new Random(5);
        Many[] all = Many.values();
        EnumSet<Many> set = EnumSet.noneOf(Many.class);
        EnumMap<Many, Integer> map = new EnumMap<>(Many.class);
        int hash = 1;
        for (int i = 0; i < 4000; i++) {
            Many key = all[random.nextInt(all.length)];
            Many end = all[random.nextInt(all.length)];
            boolean changed = switch (random.nextInt(9)) {
                case 0, 1, 2 -> set.add(key) | map.put(key, i) == null;
                case 3 -> set.remove(key) | map.remove(key) != null;
                case 4 -> key.compareTo(end) <= 0 && end.ordinal() - key.ordinal() < 9 && set.addAll(EnumSet.range(key, end));
                case 5 -> key.compareTo(end) <= 0 && end.ordinal() - key.ordinal() < 9 && set.removeAll(EnumSet.range(key, end));
                case 6 -> set.removeIf(each -> each.ordinal() % 17 == key.ordinal() % 17) | map.keySet().removeIf(each -> each.ordinal() % 13 == 1);
                case 7 -> random.nextInt(20) == 0 && set.retainAll(EnumSet.complementOf(set));
                default -> map.keySet().retainAll(set);
            };
            hash = hash * 31 + (changed ? 1 : 0) + set.size() + map.size() * 3;
            if (i % 1000 == 999) System.out.println(hash + " " + set + " " + map);
        }
    }

    public static void main(String[] args) {
        sets();
        maps();
        random();
    }
}
