// Scheduler.java
import java.util.*;
import java.util.stream.Collectors;

public class Scheduler {
    static final List<String> DAYS = Arrays.asList("Mon","Tue","Wed","Thu","Fri","Sat","Sun");
    static final List<String> SHIFTS = Arrays.asList("morning","afternoon","evening");

    static class Employee {
        final String name;
        int daysWorked = 0;
        Map<String, String> assigned = new HashMap<>(); // day -> shift

        Employee(String name) { this.name = name; }

        boolean canWork(String day) {
            return daysWorked < 5 && !assigned.containsKey(day);
        }
    }

    static int targetPerShift(int eligibleToday) {
        int cap = (int)Math.ceil(eligibleToday / 3.0);
        return Math.max(2, cap);
    }

    static Map<String, Map<String, List<String>>> samplePrefs() {
        Map<String, Map<String, List<String>>> prefs = new LinkedHashMap<>();

        prefs.put("Akhil", mapOf(
            "Mon", list("morning","evening"),
            "Tue", list("afternoon"),
            "Wed", list("morning"),
            "Thu", list("evening","afternoon"),
            "Fri", list("morning")
        ));
        prefs.put("Riya", mapOf(
            "Mon", list("evening"),
            "Tue", list("morning","afternoon"),
            "Wed", list("afternoon"),
            "Thu", list("morning"),
            "Fri", list("evening")
        ));
        prefs.put("Sam", mapOf(
            "Mon", list("morning"),
            "Tue", list("evening"),
            "Wed", list("morning","afternoon"),
            "Thu", list("afternoon"),
            "Fri", list("morning")
        ));
        prefs.put("Neha", mapOf(
            "Mon", list("afternoon"),
            "Tue", list("afternoon","evening"),
            "Wed", list("evening"),
            "Thu", list("evening"),
            "Fri", list("afternoon")
        ));
        prefs.put("Vik", mapOf(
            "Mon", list("evening"),
            "Tue", list("evening"),
            "Wed", list("evening"),
            "Thu", list("morning"),
            "Fri", list("morning")
        ));
        prefs.put("Leo", mapOf(
            "Mon", list("morning"),
            "Tue", list("afternoon"),
            "Wed", list("evening"),
            "Thu", list("afternoon"),
            "Fri", list("evening")
        ));
        prefs.put("Zoe", mapOf(
            "Sat", list("morning","afternoon","evening"),
            "Sun", list("morning","afternoon","evening")
        ));

        return prefs;
    }

    static Map<String, Map<String, List<String>>> scheduleWeek(
        Map<String, Map<String, List<String>>> prefs,
        long rngSeed
    ) {
        Random rng = new Random(rngSeed);

        // Employees
        Map<String, Employee> employees = new LinkedHashMap<>();
        for (String name : prefs.keySet()) employees.put(name, new Employee(name));

        // list of names
        Map<String, Map<String, List<String>>> schedule = new LinkedHashMap<>();
        for (String d : DAYS) {
            Map<String, List<String>> perShift = new LinkedHashMap<>();
            for (String s : SHIFTS) perShift.put(s, new ArrayList<>());
            schedule.put(d, perShift);
        }

        Map<String, Deque<AbstractMap.SimpleEntry<String, List<String>>>> carryOver = new HashMap<>();
        for (String d : DAYS) carryOver.put(d, new ArrayDeque<>());

        // helper
        java.util.function.Function<String, List<Employee>> eligible = (day) ->
            employees.values().stream().filter(e -> e.canWork(day)).collect(Collectors.toList());

        for (int di = 0; di < DAYS.size(); di++) {
            String day = DAYS.get(di);

            // Prefill with carry-over from previous day
            Deque<AbstractMap.SimpleEntry<String, List<String>>> todaysQueue = carryOver.get(day);

            // Add other eligible
            List<Employee> todaysEligible = eligible.apply(day);
            Set<String> queuedNames = todaysQueue.stream().map(AbstractMap.SimpleEntry::getKey).collect(Collectors.toSet());
            List<Employee> fresh = todaysEligible.stream().filter(e -> !queuedNames.contains(e.name)).collect(Collectors.toList());
            Collections.shuffle(fresh, rng);

            int cap = targetPerShift(todaysEligible.size());

            // Seed queue with fresh eligibles and their prefs for today
            for (Employee e : fresh) {
                List<String> p = prefs.getOrDefault(e.name, Collections.emptyMap())
                                      .getOrDefault(day, Collections.emptyList());
                todaysQueue.add(new AbstractMap.SimpleEntry<>(e.name, p));
            }

            // Preference rounds
            int maxRank = 3;
            for (int rank = 0; rank < maxRank; rank++) {
                int n = todaysQueue.size();
                for (int k = 0; k < n; k++) {
                    AbstractMap.SimpleEntry<String, List<String>> entry = todaysQueue.pollFirst();
                    String empName = entry.getKey();
                    List<String> p = entry.getValue();
                    Employee e = employees.get(empName);
                    if (!e.canWork(day)) continue;

                    String chosen = null;
                    if (rank < p.size()) {
                        String desired = p.get(rank);
                        if (schedule.get(day).get(desired).size() < cap) {
                            chosen = desired;
                        }
                    }
                    if (chosen != null) {
                        schedule.get(day).get(chosen).add(empName);
                        e.assigned.put(day, chosen);
                        e.daysWorked++;
                    } else {
                        todaysQueue.addLast(entry);
                    }
                }
            }

            // Same-day fallback: any shift with capacity
            int n = todaysQueue.size();
            for (int k = 0; k < n; k++) {
                AbstractMap.SimpleEntry<String, List<String>> entry = todaysQueue.pollFirst();
                String empName = entry.getKey();
                Employee e = employees.get(empName);
                if (!e.canWork(day)) continue;

                boolean placed = false;
                for (String s : SHIFTS) {
                    if (schedule.get(day).get(s).size() < cap) {
                        schedule.get(day).get(s).add(empName);
                        e.assigned.put(day, s);
                        e.daysWorked++;
                        placed = true;
                        break;
                    }
                }
                if (!placed) {
                    // Conflict -> push to next day
                    String nextDay = DAYS.get((di + 1) % 7);
                    List<String> nextPrefs = prefs.getOrDefault(empName, Collections.emptyMap())
                                                  .getOrDefault(nextDay, Collections.emptyList());
                    carryOver.get(nextDay).add(new AbstractMap.SimpleEntry<>(empName, nextPrefs));
                }
            }

            // Guarantee minimum 2 per shift
            for (String s : SHIFTS) {
                while (schedule.get(day).get(s).size() < 2) {
                    List<Employee> cand = eligible.apply(day);
                    if (cand.isEmpty()) break;
                    Employee pick = cand.get(rng.nextInt(cand.size()));
                    schedule.get(day).get(s).add(pick.name);
                    pick.assigned.put(day, s);
                    pick.daysWorked++;
                }
            }
        }

        return schedule;
    }

    static void printSchedule(Map<String, Map<String, List<String>>> schedule) {
        System.out.println("============================================================");
        System.out.println("Final Weekly Schedule");
        System.out.println("============================================================");
        for (String day : DAYS) {
			// Skip if all shifts are empty
			boolean allEmpty = SHIFTS.stream().allMatch(s -> schedule.get(day).get(s).isEmpty());
			if (allEmpty) continue;

			System.out.println("\n" + day + ":");
			for (String s : SHIFTS) {
				List<String> crew = schedule.get(day).get(s);
				String line = crew.isEmpty() ? "—" : String.join(", ", crew);
				System.out.printf("  %-10s: %s%n", capitalize(s), line);
			}
		}
    }


    static List<String> list(String... xs) { return Arrays.asList(xs); }

    @SafeVarargs
    static <K,V> Map<K,V> mapOf(Object... kvs) {
        Map<K,V> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kvs.length; i += 2) {
            @SuppressWarnings("unchecked") K k = (K) kvs[i];
            @SuppressWarnings("unchecked") V v = (V) kvs[i+1];
            m.put(k, v);
        }
        return m;
    }

    static String capitalize(String s) {
        return s.substring(0,1).toUpperCase() + s.substring(1);
    }

    public static void main(String[] args) {
        Map<String, Map<String, List<String>>> prefs = samplePrefs();
        Map<String, Map<String, List<String>>> schedule = scheduleWeek(prefs, 7L);
        printSchedule(schedule);
    }
}
