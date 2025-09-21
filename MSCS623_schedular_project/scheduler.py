# scheduler.py
import math
import random
from collections import defaultdict, deque
from typing import Dict, List, Tuple

DAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"]
SHIFTS = ["morning", "afternoon", "evening"]

class Employee:
    def __init__(self, name: str):
        self.name = name
        self.days_worked = 0                 # max 5
        self.assigned: Dict[str, str] = {}   # day -> shift

    def can_work(self, day: str) -> bool:
        return (self.days_worked < 5) and (day not in self.assigned)

def target_per_shift(num_eligible_today: int) -> int:
    # Soft capacity per shift (for “full” detection), always >= 2
    return max(2, math.ceil(num_eligible_today / 3))

def schedule_week(
    employee_prefs: Dict[str, Dict[str, List[str]]],
    rng_seed: int = 42
) -> Dict[str, Dict[str, List[str]]]:
    """
    employee_prefs: {
      "Akhil": {"Mon": ["morning","evening"], "Tue": ["afternoon"], ...},
      "Riya":  {"Mon": ["evening"], "Tue": ["morning","afternoon"], ...},
      ...
    }
    Returns weekly schedule: { day: { shift: [employees...] } }
    """
    rng = random.Random(rng_seed)

    # Create Employee objects
    employees: Dict[str, Employee] = {name: Employee(name) for name in employee_prefs}

    # Final schedule structure
    schedule: Dict[str, Dict[str, List[str]]] = {
        d: {s: [] for s in SHIFTS} for d in DAYS
    }

    # Carry-over queue for next-day placement when a preferred shift is “full”
    carry_over: Dict[str, deque] = {d: deque() for d in DAYS}

    # Helper to list eligible employees for a given day
    def eligible(day: str) -> List[Employee]:
        return [e for e in employees.values() if e.can_work(day)]

    # Core day-by-day assignment
    for i, day in enumerate(DAYS):
        # Start with anyone carried over to this day (from previous day's full conflicts)
        todays_queue: deque[Tuple[str, List[str]]] = carry_over[day]

        # Everyone eligible today who isn’t already in the queue
        todays_eligible = [e for e in eligible(day) if e.name not in {n for n,_ in todays_queue}]
        rng.shuffle(todays_eligible)

        # Compute soft capacity per shift
        cap = target_per_shift(len(todays_eligible))

        # 1) Preference rounds (rank 0, then 1, then 2…)
        max_rank = 3  # morning/afternoon/evening at most
        # Seed queue with normal eligible people and their prefs for today
        for e in todays_eligible:
            prefs = employee_prefs.get(e.name, {}).get(day, [])
            todays_queue.append((e.name, prefs))

        # Try placing by rank first
        for rank in range(max_rank):
            # Iterate over a snapshot length since we might requeue
            for _ in range(len(todays_queue)):
                emp_name, prefs = todays_queue.popleft()
                e = employees[emp_name]
                if not e.can_work(day):
                    continue
                chosen = None
                if rank < len(prefs):
                    desired = prefs[rank]
                    if len(schedule[day][desired]) < cap:
                        chosen = desired
                if chosen:
                    schedule[day][chosen].append(emp_name)
                    e.assigned[day] = chosen
                    e.days_worked += 1
                else:
                    # Could not place at this rank; keep for next rounds
                    todays_queue.append((emp_name, prefs))

        # 2) Same-day fallback: assign remaining queue to any shift with capacity
        for _ in range(len(todays_queue)):
            emp_name, prefs = todays_queue.popleft()
            e = employees[emp_name]
            if not e.can_work(day):
                continue
            # any shift with space
            placed = False
            for s in SHIFTS:
                if len(schedule[day][s]) < cap:
                    schedule[day][s].append(emp_name)
                    e.assigned[day] = s
                    e.days_worked += 1
                    placed = True
                    break
            if not placed:
                # Mark to try tomorrow (conflict -> next day)
                next_day = DAYS[(i + 1) % 7]
                carry_over[next_day].append((emp_name, employee_prefs.get(emp_name, {}).get(next_day, [])))

        # 3) Guarantee minimum staffing: at least 2 per shift
        for s in SHIFTS:
            while len(schedule[day][s]) < 2:
                # pick a random eligible not yet assigned today
                cand = [e for e in employees.values() if e.can_work(day)]
                if not cand:
                    break  # no one left
                pick = rng.choice(cand)
                schedule[day][s].append(pick.name)
                pick.assigned[day] = s
                pick.days_worked += 1

    return schedule

def print_schedule(schedule: Dict[str, Dict[str, List[str]]]):
    print("=" * 60)
    print("Final Weekly Schedule")
    print("=" * 60)
    for day in DAYS:
        # Skip printing if all shifts are empty
        if all(len(schedule[day][s]) == 0 for s in SHIFTS):
            continue
        print(f"\n{day}:")
        for s in SHIFTS:
            crew = ", ".join(schedule[day][s]) if schedule[day][s] else "—"
            print(f"  {s.capitalize():<10}: {crew}")

if __name__ == "__main__":
    # --- SAMPLE DATA (replace with real inputs later) ---
    # You can give 1 or multiple ranked preferences per day (bonus supported).
    prefs = {
        "Akhil": {
            "Mon": ["morning", "evening"],
            "Tue": ["afternoon"],
            "Wed": ["morning"],
            "Thu": ["evening", "afternoon"],
            "Fri": ["morning"],
        },
        "Riya": {
            "Mon": ["evening"],
            "Tue": ["morning", "afternoon"],
            "Wed": ["afternoon"],
            "Thu": ["morning"],
            "Fri": ["evening"],
        },
        "Sam": {
            "Mon": ["morning"],
            "Tue": ["evening"],
            "Wed": ["morning", "afternoon"],
            "Thu": ["afternoon"],
            "Fri": ["morning"],
        },
        "Neha": {
            "Mon": ["afternoon"],
            "Tue": ["afternoon", "evening"],
            "Wed": ["evening"],
            "Thu": ["evening"],
            "Fri": ["afternoon"],
        },
        "Vik": {
            "Mon": ["evening"],
            "Tue": ["evening"],
            "Wed": ["evening"],
            "Thu": ["morning"],
            "Fri": ["morning"],
        },
        "Leo": {
            "Mon": ["morning"],
            "Tue": ["afternoon"],
            "Wed": ["evening"],
            "Thu": ["afternoon"],
            "Fri": ["evening"],
        },
        # weekend-only preferences still work; min staffing will fill as needed
        "Zoe": {
            "Sat": ["morning", "afternoon", "evening"],
            "Sun": ["morning", "afternoon", "evening"],
        },
    }

    sched = schedule_week(prefs, rng_seed=7)
    print_schedule(sched)
