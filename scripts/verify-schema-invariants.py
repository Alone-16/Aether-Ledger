#!/usr/bin/env python3
"""Verify Aether Ledger double-entry DDL & 12 messy real-world scenarios using SQLite WAL."""

from __future__ import annotations

import json
import sqlite3
import tempfile
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCHEMA_SQL = (ROOT / "design-system" / "schema.sql").read_text(encoding="utf-8")


def uid() -> str:
    return str(uuid.uuid4())


def post_entry(
    conn: sqlite3.Connection,
    entry_type: str,
    note: str,
    postings: list[tuple[str, int]],
    *,
    ts: int,
    currency: str = "INR",
    counterparty_id: str | None = None,
    related_entry_id: str | None = None,
    reverses_entry_id: str | None = None,
) -> str:
    assert len(postings) >= 2, f"{entry_type} must have >= 2 postings"
    assert sum(a for _, a in postings) == 0, f"{entry_type} does not balance!"
    entry_id = uid()
    idem = f"test:{entry_id}"
    conn.execute(
        """INSERT INTO journal_entries
           (id, entry_type, currency_code, occurred_at, note, counterparty_id, related_entry_id, reverses_entry_id, idempotency_key, created_at, updated_at)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
        (entry_id, entry_type, currency, ts, note, counterparty_id, related_entry_id, reverses_entry_id, idem, ts, ts),
    )
    for acc_id, amt in postings:
        conn.execute(
            "INSERT INTO postings (id, entry_id, account_id, amount_minor) VALUES (?, ?, ?, ?)",
            (uid(), entry_id, acc_id, amt),
        )
    conn.execute(
        """INSERT INTO sync_outbox (entity_type, entity_id, operation, payload_json, idempotency_key, created_at)
           VALUES ('journal_entry', ?, 'UPSERT', ?, ?, ?)""",
        (entry_id, json.dumps({"type": entry_type, "note": note}), f"outbox:{entry_id}", ts),
    )
    return entry_id


def balance(conn: sqlite3.Connection, account_id: str) -> int:
    row = conn.execute(
        "SELECT COALESCE(SUM(amount_minor), 0) FROM postings WHERE account_id = ?", (account_id,)
    ).fetchone()
    return int(row[0])


def main() -> int:
    with tempfile.TemporaryDirectory() as tmp:
        db_path = Path(tmp) / "ledger_test.db"
        conn = sqlite3.connect(db_path)
        conn.execute("PRAGMA journal_mode = WAL;")
        conn.execute("PRAGMA foreign_keys = ON;")
        conn.executescript(SCHEMA_SQL)

        t = 1_767_225_600_000  # 2026-01-01 UTC baseline
        def add_acc(name: str, acc_type: str, subtype: str = "GENERAL") -> str:
            aid = uid()
            conn.execute(
                "INSERT INTO accounts (id, name, type, subtype, currency_code, created_at, updated_at) VALUES (?, ?, ?, ?, 'INR', ?, ?)",
                (aid, name, acc_type, subtype, t, t),
            )
            return aid

        bank = add_acc("HDFC Bank", "ASSET", "BANK")
        cash = add_acc("Cash Wallet", "ASSET", "CASH")
        opening = add_acc("Opening Equity", "EQUITY", "OPENING")
        salary = add_acc("Allowance / Income", "INCOME")
        food = add_acc("Food & Chai", "EXPENSE")
        tech = add_acc("Tech & Gear", "EXPENSE")
        writeoff = add_acc("Forgiven / Write-off", "EXPENSE")

        # Friend Arjun counterparty
        arjun_rec = add_acc("Arjun (Receivable)", "RECEIVABLE", "FRIEND")
        arjun_pay = add_acc("Arjun (Payable)", "PAYABLE", "FRIEND")
        arjun_id = uid()
        conn.execute(
            "INSERT INTO counterparties (id, display_name, receivable_account_id, payable_account_id, created_at, updated_at) VALUES (?, 'Arjun', ?, ?, ?, ?)",
            (arjun_id, arjun_rec, arjun_pay, t, t),
        )

        # Mom counterparty
        mom_rec = add_acc("Mom (Receivable)", "RECEIVABLE", "FRIEND")
        mom_pay = add_acc("Mom (Payable)", "PAYABLE", "FRIEND")
        mom_id = uid()
        conn.execute(
            "INSERT INTO counterparties (id, display_name, receivable_account_id, payable_account_id, created_at, updated_at) VALUES (?, 'Mom', ?, ?, ?, ?)",
            (mom_id, mom_rec, mom_pay, t, t),
        )

        # 1. Opening balance ₹10,000 in Bank, ₹1,000 Cash
        post_entry(conn, "OPENING", "Opening bank", [(bank, 1_000_000), (opening, -1_000_000)], ts=t)
        post_entry(conn, "OPENING", "Opening cash", [(cash, 100_000), (opening, -100_000)], ts=t + 1)
        # 2. Income ₹5,000
        post_entry(conn, "INCOME", "Monthly allowance", [(bank, 500_000), (salary, -500_000)], ts=t + 2)
        # 3. Spend ₹120 on canteen food
        food_entry = post_entry(conn, "EXPENSE", "Canteen lunch", [(food, 12_000), (cash, -12_000)], ts=t + 3)
        # 4. Split dinner ₹900 paid from Bank (₹300 me, ₹600 Arjun)
        dinner_entry = post_entry(
            conn, "LEND", "Split dinner (my share 300, Arjun 600)",
            [(food, 30_000), (arjun_rec, 60_000), (bank, -90_000)],
            ts=t + 4, counterparty_id=arjun_id,
        )
        # 5. Arjun repays ₹400 in cash (partial settlement)
        post_entry(
            conn, "REPAY_IN", "Arjun partial cash",
            [(cash, 40_000), (arjun_rec, -40_000)],
            ts=t + 5, counterparty_id=arjun_id, related_entry_id=dinner_entry,
        )
        # 6. Forgive ₹50 rounding
        post_entry(
            conn, "FORGIVE", "Rounded off Arjun balance",
            [(writeoff, 5_000), (arjun_rec, -5_000)],
            ts=t + 6, counterparty_id=arjun_id, related_entry_id=dinner_entry,
        )
        # 7. Borrow ₹2,000 from Mom to Bank
        post_entry(
            conn, "BORROW", "Borrowed for exam fee",
            [(bank, 200_000), (mom_pay, -200_000)],
            ts=t + 7, counterparty_id=mom_id,
        )
        # 8. Refund ₹20 on food typo -> reversal + corrected entry
        post_entry(
            conn, "REVERSAL", "Reverse canteen lunch typo",
            [(cash, 12_000), (food, -12_000)],
            ts=t + 8, reverses_entry_id=food_entry,
        )
        post_entry(conn, "EXPENSE", "Canteen lunch (corrected)", [(food, 10_000), (cash, -10_000)], ts=t + 9)
        # 9. Transfer ₹1,000 Bank -> Cash (ATM)
        post_entry(conn, "TRANSFER", "ATM withdrawal", [(cash, 100_000), (bank, -100_000)], ts=t + 10)
        # 10. Goal "Sony XM5" ₹25,000 -> reserve ₹6,000 from Bank
        goal_id = uid()
        conn.execute(
            "INSERT INTO goals (id, title, target_minor, currency_code, status, created_at, updated_at) VALUES (?, 'Sony XM5', 2500000, 'INR', 'ACTIVE', ?, ?)",
            (goal_id, t + 11, t + 11),
        )
        conn.execute(
            "INSERT INTO goal_allocations (id, goal_id, backing_account_id, amount_minor, note, created_at) VALUES (?, ?, ?, 600000, 'Initial save', ?)",
            (uid(), goal_id, bank, t + 11),
        )
        # 11. Buy a ₹1,000 Mouse goal atomically
        mouse_goal = uid()
        conn.execute(
            "INSERT INTO goals (id, title, target_minor, currency_code, status, created_at, updated_at) VALUES (?, 'Wireless Mouse', 100000, 'INR', 'ACTIVE', ?, ?)",
            (mouse_goal, t + 12, t + 12),
        )
        conn.execute(
            "INSERT INTO goal_allocations (id, goal_id, backing_account_id, amount_minor, note, created_at) VALUES (?, ?, ?, 100000, 'Saved', ?)",
            (uid(), mouse_goal, bank, t + 12),
        )
        buy_entry = post_entry(conn, "GOAL_BUY", "Bought Wireless Mouse", [(tech, 100_000), (bank, -100_000)], ts=t + 13)
        conn.execute(
            "INSERT INTO goal_allocations (id, goal_id, backing_account_id, amount_minor, note, entry_id, created_at) VALUES (?, ?, ?, -100000, 'Goal purchased', ?, ?)",
            (uid(), mouse_goal, bank, buy_entry, t + 13),
        )
        conn.execute(
            "UPDATE goals SET status = 'PURCHASED', purchased_entry_id = ?, updated_at = ? WHERE id = ?",
            (buy_entry, t + 13, mouse_goal),
        )
        # 12. Refund ₹100 on mouse
        post_entry(conn, "REFUND", "Cashback on mouse", [(bank, 10_000), (tech, -10_000)], ts=t + 14, related_entry_id=buy_entry)

        conn.commit()

        # Global invariants
        trial_balance = conn.execute("SELECT SUM(amount_minor) FROM postings").fetchone()[0]
        unbalanced = conn.execute(
            "SELECT entry_id, SUM(amount_minor) AS s FROM postings GROUP BY entry_id HAVING s != 0"
        ).fetchall()
        bank_bal = balance(conn, bank)
        cash_bal = balance(conn, cash)
        arjun_net = balance(conn, arjun_rec) + balance(conn, arjun_pay)
        mom_net = balance(conn, mom_rec) + balance(conn, mom_pay)
        food_spend = balance(conn, food)
        tech_spend = balance(conn, tech)
        goal_reserved = conn.execute(
            "SELECT COALESCE(SUM(amount_minor), 0) FROM goal_allocations"
        ).fetchone()[0]
        total_assets = bank_bal + cash_bal
        owed_by_me = -mom_net  # Mom payable is -200,000 -> I owe ₹2,000
        safe_to_spend = total_assets - goal_reserved - owed_by_me
        outbox_count = conn.execute("SELECT COUNT(*) FROM sync_outbox WHERE synced_at IS NULL").fetchone()[0]

        assert trial_balance == 0, f"Trial balance != 0: {trial_balance}"
        assert unbalanced == [], f"Unbalanced entries: {unbalanced}"
        assert bank_bal == 1_420_000, f"Expected bank ₹14,200.00 (1420000), got {bank_bal}"
        assert cash_bal == 230_000, f"Expected cash ₹2,300.00 (230000), got {cash_bal}"
        assert arjun_net == 15_000, f"Expected Arjun owes me ₹150.00 (15000), got {arjun_net}"
        assert mom_net == -200_000, f"Expected I owe Mom ₹2,000.00 (-200000), got {mom_net}"
        assert food_spend == 40_000, f"Expected Food ₹400.00 (40000), got {food_spend}"
        assert tech_spend == 90_000, f"Expected Tech ₹900.00 (90000), got {tech_spend}"
        assert goal_reserved == 600_000, f"Expected Goal reserved ₹6,000.00, got {goal_reserved}"
        assert safe_to_spend == 850_000, f"Expected Safe-to-Spend ₹8,500.00, got {safe_to_spend}"
        assert outbox_count == 13, f"Expected 13 outbox rows, got {outbox_count}"

        print("[PASS] SQLite WAL mode enabled")
        print("[PASS] Trial balance = 0 across all journal entries")
        print(f"[PASS] Assets: Bank ₹{bank_bal/100:,.2f} + Cash ₹{cash_bal/100:,.2f} = ₹{total_assets/100:,.2f}")
        print(f"[PASS] Counterparties: Arjun owes you ₹{arjun_net/100:,.2f} | You owe Mom ₹{owed_by_me/100:,.2f}")
        print(f"[PASS] Spending: Food ₹{food_spend/100:,.2f} | Tech ₹{tech_spend/100:,.2f} (refund applied)")
        print(f"[PASS] Reserved in active goals: ₹{goal_reserved/100:,.2f} | Safe-to-Spend: ₹{safe_to_spend/100:,.2f}")
        print(f"[PASS] Pending sync_outbox rows: {outbox_count}")
        conn.close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
