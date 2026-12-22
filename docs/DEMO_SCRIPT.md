# December demo script

About 10 minutes. It shows what the demo must show (REQUIREMENTS.md, "December demo:
definition of done"): **one complete workflow** (schedule, assign, complete, view in history),
**one overdue task** and **one denied action**. Everything is fictional local demo data.

Passwords are in the README's demo users table. The app starts fresh on every run, so the
steps below always work in this order.

## Before you start
1. In a terminal in the project folder, run `./mvnw spring-boot:run`.
2. Wait for `Started TorqueBookApplication`, then open http://localhost:8080.

## 1. The overdue task (Administrator, `demo.admin`)
1. Log in. The dashboard shows **Overdue (2)**: EQ-003 Ventilation Fan and EQ-004 Hydraulic
   Pump, both marked OVERDUE.
2. Say: "Overdue is not stored. It is any open task whose due date is before today, in the one
   time zone set for the whole installation."

## 2. Schedule (still Administrator)
1. **Equipment** > **Register equipment**: Bay A, code `EQ-005`, name `Shop Air Compressor 2`,
   model `AC-200`. Press **Register equipment**.
2. On its page, choose **Schedule maintenance**: card TC-001, due date three days from today.
   Press **Schedule**. You see "Maintenance scheduled."
3. Log out.

## 3. Assign (Supervisor, `demo.supervisor`)
1. Log in. **Tasks** shows the new EQ-005 task. Open it and choose **Assign this task**.
2. The list offers only the people of Bay A. Choose **Taylor Technician** and press **Assign**.
3. Say: "The list is a convenience. The server checks the person again, so a forged id from
   another work center gets a 404."
4. Log out.

## 4. The denied action (Department Manager, `demo.manager`)
1. Log in and open the same task. There is no "Record completion" link.
2. Type `/complete` at the end of the address (for example `http://localhost:8080/tasks/5/complete`)
   and press Enter. The **403 - Not allowed** page appears.
3. Say: "Hiding the link is only tidiness. The server refuses on its own, because the approved
   permission table says the person who did the work signs off, not the manager."
4. Log out.

## 5. Complete (Technician, `demo.tech`)
1. Log in. The dashboard's **Assigned to me** shows the EQ-005 task. Open it and choose
   **Record completion**.
2. The form shows the safety text and the eight steps. Type a note, for example
   `Drained the tank. No leaks.`, and press **Record completion**.
3. The task now shows **Completed**, with Taylor's name, the time and the note. Say: "The next
   one was scheduled automatically from the card's frequency." (The message names its due date
   to people who may see it; Taylor is told only "Completion recorded." because the new task
   is not assigned to anyone yet. The Supervisor sees it under **Tasks**.)
4. Optional: press the browser's Back button. The form will not open again: "This task has
   already been completed." Only one record can exist for a task.

## 6. View in history (Technician, then Supervisor)
1. Still as Taylor, choose **History**: only Taylor's own work is listed. Open the record.
2. Say: "This record cannot be edited. It keeps the card's revision and the machine as they
   were on the day, so a later change cannot rewrite the past."
3. Log out and log in as `demo.supervisor`. **History** lists the same record, because it was
   done in their work center.

## 7. Optional extras (Administrator, `demo.admin`), about 3 more minutes
1. **Task cards**, open TC-001, **Revise this card**: change a step, save. It is now revision 2,
   and "Earlier revisions" lists revision 1, which still opens. Open **History**, the record
   from part 5, **Instructions followed**: it shows the revision Taylor actually worked from.
2. **Users**, **Add a user**: a Technician in Bay A with a temporary password. Say: "They must
   choose their own password at first login. Disabling someone logs them out at once and
   hands their open tasks back."
3. **Audit log**: every step of this demo is listed, including the denied action from part 4.

## 8. Optional: the calculators (any user), about 3 more minutes
1. **Calculator**: type `(2+3)*4`, **Calculate**: 20, and it appears under "Your history".
   Type `1/0`: a message, and nothing is added to the history. Say: "This is my Python class
   project rewritten in Java: a regex tokenizer, the shunting-yard algorithm, a stack. Errors
   are exceptions, so a bad result can never be saved or reused."
2. **Workshop torque calculators**, part 2: desired torque 100 N·m, L 300, E 50, mm:
   **85.7 N·m**. Point at the formula and "With your numbers". Say: "Torque is safety-critical,
   so every result shows how it was calculated, and the manufacturer's specification stays
   the authority. The arithmetic is decimal, not floating point."
3. **Graph**: `tan(x)`, **Draw**, then **Zoom in**. Say: "No JavaScript. The server
   calculates 601 points and writes the picture as SVG; zoom is a link, and the server
   samples again."

## If something goes wrong
- Stop the app with Ctrl+C and start it again: the data resets.
- If a page shows **500 - Something went wrong**, the details are in the terminal window.
