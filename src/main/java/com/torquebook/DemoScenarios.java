package com.torquebook;

import com.torquebook.domain.Frequency;
import com.torquebook.tasks.TaskCardInput;
import java.util.List;

/**
 * The extra demo scenarios: the same application shown as two other kinds of business.
 * Everything here is FICTIONAL sample data: invented company names, machines and procedures.
 * No real company's name, equipment list or procedure is used.
 *
 * A scenario is plain data (records are like C++ structs with a constructor). DemoDataSeeder
 * turns the data into rows by calling the same services a logged-in Administrator would, so
 * every rule (names, unique codes, permissions) applies to demo data too.
 *
 * Choose one at startup with the setting torquebook.demo.scenario:
 *   auto-shop  (the default: the original demo, built directly in DemoDataSeeder)
 *   collision  (a collision repair and refinish shop)
 *   telecom    (a telecommunications network operator with field sites)
 *
 * All scenarios use the same six demo usernames and passwords, so the README table stays valid.
 */
public final class DemoScenarios {

    private DemoScenarios() {}

    /** One department and the work centers inside it. */
    public record Dept(String name, List<String> workCenters) {}

    /** One machine and the work center it stands in. */
    public record Machine(String workCenter, String name, String code, String model, String serial) {}

    /** One scheduled task: due this many days from today (negative = overdue). */
    public record Due(String machineCode, String cardCode, int daysFromToday) {}

    /** Work that the seeder assigns and signs off, so the History page is not empty. */
    public record Done(String machineCode, String cardCode, int dueDaysFromToday, String notes) {}

    /**
     * Where the six demo people work. techOne shares the supervisor's work center; techTwo and
     * techThree are in two other work centers, so every seeded task has somebody to go to.
     */
    public record Staff(String managerDepartment, String supervisorWorkCenter,
                        String techTwoWorkCenter, String techThreeWorkCenter) {}

    public record Scenario(String key, String businessName, List<Dept> departments, List<Machine> machines,
                           List<TaskCardInput> cards, List<Due> tasks, List<Done> completed, Staff staff) {}

    public static final String DEFAULT = "auto-shop";

    public static List<String> keys() {
        return List.of(DEFAULT, "collision", "telecom");
    }

    /** The scenario for a setting value, or null for the default (built in DemoDataSeeder). */
    public static Scenario find(String key) {
        return switch (key) {
            case "collision" -> collision();
            case "telecom" -> telecom();
            default -> null;
        };
    }

    // ------------------------------------------------------------------------------------
    // A collision repair and refinish shop. Its customers' cars are NOT in TorqueBook: this is
    // the shop's OWN equipment. The story: insurers and vehicle makers that send work to a
    // shop want proof that the frame bench, welder and paint booth are maintained and
    // calibrated. The History page is that proof.
    // ------------------------------------------------------------------------------------
    static Scenario collision() {
        return new Scenario("collision", "Demo Collision & Refinish Center",
            List.of(new Dept("Body and Frame", List.of("Frame Bay", "Body Repair Bay")),
                    new Dept("Refinish", List.of("Paint Booth"))),
            List.of(new Machine("Frame Bay", "Frame Straightening Bench", "EQ-101", "FB-3000", "DEMO-SN-0101"),
                    new Machine("Frame Bay", "Electronic Measuring System", "EQ-102", "MS-20", "DEMO-SN-0102"),
                    new Machine("Body Repair Bay", "Resistance Spot Welder", "EQ-103", "SW-9", "DEMO-SN-0103"),
                    new Machine("Body Repair Bay", "Two-Post Vehicle Lift", "EQ-104", "VL-10", "DEMO-SN-0104"),
                    new Machine("Paint Booth", "Downdraft Paint Booth", "EQ-105", "PB-27", "DEMO-SN-0105"),
                    new Machine("Paint Booth", "Paint Mixing Scale", "EQ-106", "PS-5", "DEMO-SN-0106")),
            List.of(
                new TaskCardInput("CR-001", "Frame Bench - Monthly Anchor and Chain Inspection",
                    "Model FB-3000 frame straightening bench", Frequency.MONTHLY, 45,
                    "flashlight, chain wear gauge, torque wrench",
                    "shop rags, hydraulic fluid",
                    "no vehicle on the bench; release all hydraulic pressure; wear gloves and eye protection",
                    List.of("Confirm the bench is empty and pressure is released.",
                            "Inspect each pulling chain for stretched, bent or cracked links.",
                            "Inspect anchor clamps and pinch-weld jaws for wear.",
                            "Check tower rollers and locking pins move freely.",
                            "Check hydraulic hoses and rams for leaks.",
                            "Check reservoir level, top up if low.",
                            "Tag out any damaged chain or clamp and record its number.",
                            "Record findings and sign off.")),
                new TaskCardInput("CR-002", "Measuring System - Quarterly Calibration Check",
                    "Model MS-20 electronic measuring system", Frequency.QUARTERLY, 60,
                    "reference bar supplied with the system, lint-free cloth",
                    "lens cleaner",
                    "handle targets and the scanner with care; keep the floor clear of trip hazards",
                    List.of("Clean the scanner window and all targets.",
                            "Mount the reference bar as shown in the system manual.",
                            "Run the built-in self check.",
                            "Measure the reference bar three times.",
                            "Compare each reading with the value printed on the bar.",
                            "If any reading is outside tolerance, take the system out of service.",
                            "Print or save the check report and sign off.")),
                new TaskCardInput("CR-003", "Spot Welder - Monthly Tip and Coolant Check",
                    "Model SW-9 resistance spot welder", Frequency.MONTHLY, 30,
                    "tip dresser, flashlight, test coupons",
                    "coolant, replacement electrode tips",
                    "disconnect power before touching the arms; welding gloves and face shield for test welds",
                    List.of("Disconnect power.",
                            "Inspect cables and arms for damage.",
                            "Check coolant level, top up if low.",
                            "Dress or replace the electrode tips.",
                            "Reconnect power.",
                            "Make two test welds on scrap coupons and peel-test them.",
                            "Record tip condition and test result, sign off.")),
                new TaskCardInput("CR-004", "Vehicle Lift - Monthly Safety Inspection",
                    "Model VL-10 two-post lift", Frequency.MONTHLY, 30,
                    "flashlight, torque wrench, tape measure",
                    "cable lubricant, shop rags",
                    "lift empty and fully lowered; keep others clear while cycling the lift",
                    List.of("Confirm the lift is empty.",
                            "Inspect cables and pulleys for fraying or wear.",
                            "Inspect arm pads and arm restraints.",
                            "Check anchor bolt torque.",
                            "Raise the lift and confirm the safety locks engage at each stop.",
                            "Check hydraulic lines and the power unit for leaks.",
                            "Lower the lift, record findings and sign off.")),
                new TaskCardInput("CR-005", "Paint Booth - Weekly Filter and Airflow Check",
                    "Model PB-27 downdraft paint booth", Frequency.WEEKLY, 20,
                    "manometer reading sheet, flashlight",
                    "intake filters, exhaust filters",
                    "booth off and no spraying in progress; respirator when handling used exhaust filters",
                    List.of("Confirm the booth is off and empty.",
                            "Read the manometer and note the pressure.",
                            "Inspect intake filters, replace if loaded.",
                            "Inspect exhaust filters, replace if loaded.",
                            "Check door seals and light covers.",
                            "Run the booth 5 minutes and read the manometer again.",
                            "Record both readings and filters changed, sign off.")),
                new TaskCardInput("CR-006", "Paint Mixing Scale - Monthly Accuracy Check",
                    "Model PS-5 mixing scale", Frequency.MONTHLY, 15,
                    "set of check weights",
                    "lint-free cloth",
                    "keep the mixing room ventilated; no open flame",
                    List.of("Clean the weighing pan.",
                            "Level the scale.",
                            "Zero the scale.",
                            "Weigh each check weight and note the reading.",
                            "If any reading is outside tolerance, take the scale out of service.",
                            "Record the readings and sign off."))),
            List.of(new Due("EQ-105", "CR-005", -2),      // overdue
                    new Due("EQ-104", "CR-004", -6),      // overdue
                    new Due("EQ-101", "CR-001", 4),
                    new Due("EQ-103", "CR-003", 9),
                    new Due("EQ-106", "CR-006", 20)),
            List.of(new Done("EQ-102", "CR-002", 0,
                    "Three readings within tolerance. Report saved for the next insurer audit.")),
            new Staff("Body and Frame", "Frame Bay", "Body Repair Bay", "Paint Booth"));
    }

    // ------------------------------------------------------------------------------------
    // A telecommunications network operator: many unattended sites, each with power and
    // cooling equipment that must work when the mains fail. Regions are work centers.
    // ------------------------------------------------------------------------------------
    static Scenario telecom() {
        return new Scenario("telecom", "Demo Telecom Network Services",
            List.of(new Dept("Network Field Operations", List.of("North Region Sites", "South Region Sites")),
                    new Dept("Switching and Data Facilities", List.of("Central Office"))),
            List.of(new Machine("North Region Sites", "Site N-014 Backup Generator", "EQ-201", "SG-30", "DEMO-SN-0201"),
                    new Machine("North Region Sites", "Site N-014 Battery Plant", "EQ-202", "BP-48", "DEMO-SN-0202"),
                    new Machine("South Region Sites", "Site S-007 Tower Lighting", "EQ-203", "TL-2", "DEMO-SN-0203"),
                    new Machine("South Region Sites", "Site S-007 Shelter Air Conditioner", "EQ-204", "SA-5", "DEMO-SN-0204"),
                    new Machine("Central Office", "Central Office UPS", "EQ-205", "UP-80", "DEMO-SN-0205"),
                    new Machine("Central Office", "Central Office Rectifier Plant", "EQ-206", "RP-600", "DEMO-SN-0206")),
            List.of(
                new TaskCardInput("TN-001", "Site Generator - Monthly Run Test",
                    "Model SG-30 site backup generator", Frequency.MONTHLY, 45,
                    "multimeter, battery tester, flashlight",
                    "coolant, shop rags, spill pads",
                    "hearing protection; no open flame near fuel; tell the network operations desk before the test",
                    List.of("Tell the operations desk the site will be on generator.",
                            "Check fuel, oil and coolant levels.",
                            "Inspect battery terminals and test charge.",
                            "Start the generator and transfer the site load.",
                            "Run 20 minutes, record voltage and frequency every 5 minutes.",
                            "Transfer back to mains and let the generator cool down.",
                            "Check for leaks and confirm the generator is back in automatic.",
                            "Tell the operations desk the test is over, sign off.")),
                new TaskCardInput("TN-002", "Battery Plant - Quarterly Voltage and Terminal Check",
                    "Model BP-48 battery plant", Frequency.QUARTERLY, 60,
                    "insulated tools, multimeter, torque wrench, thermometer",
                    "terminal protectant, shop rags",
                    "insulated tools only; remove rings and watches; eye protection and gloves",
                    List.of("Record the plant float voltage.",
                            "Measure and record the voltage of each battery.",
                            "Measure and record room temperature.",
                            "Inspect each battery for swelling, cracks or leaks.",
                            "Inspect terminals for corrosion, clean and protect if needed.",
                            "Check terminal torque on a sample of connections.",
                            "Report any battery outside the allowed range, sign off.")),
                new TaskCardInput("TN-003", "Tower Lighting - Quarterly Ground Inspection",
                    "Model TL-2 tower lighting system", Frequency.QUARTERLY, 30,
                    "binoculars, flashlight",
                    "none",
                    "ground level only: this card does not authorize climbing; stay clear of the fenced base in storms",
                    List.of("View every light level from the ground with binoculars.",
                            "Cover the photocell and confirm the lights switch on.",
                            "Open the controller cabinet, check for alarms.",
                            "Check the alarm reaches the operations desk.",
                            "Inspect the cabinet for water, insects or damage.",
                            "Record any lamp that is out and report it at once, sign off.")),
                new TaskCardInput("TN-004", "Shelter Air Conditioner - Quarterly Filter and Coil Service",
                    "Model SA-5 shelter air conditioner", Frequency.QUARTERLY, 45,
                    "screwdriver set, coil brush, thermometer",
                    "air filters, coil cleaner",
                    "switch the unit off at the disconnect before opening panels; watch the shelter temperature",
                    List.of("Record the shelter temperature.",
                            "Switch the unit off at the disconnect.",
                            "Replace the air filter.",
                            "Brush and clean the condenser coil.",
                            "Clear the condensate drain.",
                            "Switch the unit on, confirm cold air within 10 minutes.",
                            "Confirm the high-temperature alarm is clear, sign off.")),
                new TaskCardInput("TN-005", "UPS - Monthly Status and Alarm Check",
                    "Model UP-80 uninterruptible power supply", Frequency.MONTHLY, 20,
                    "flashlight",
                    "none",
                    "do not open the cabinet; do not press transfer or bypass controls under this card",
                    List.of("Read and record input and output voltage from the display.",
                            "Read and record load percentage and battery runtime.",
                            "Check the alarm history since the last check.",
                            "Confirm the room is cool and the vents are clear.",
                            "Report any active alarm at once, sign off.")),
                new TaskCardInput("TN-006", "Rectifier Plant - Semiannual Module and Alarm Test",
                    "Model RP-600 rectifier plant", Frequency.SEMIANNUAL, 60,
                    "insulated tools, multimeter",
                    "none",
                    "insulated tools only; one module at a time; tell the network operations desk before the test",
                    List.of("Tell the operations desk the test is starting.",
                            "Record plant voltage and total load.",
                            "Confirm every rectifier module shares load.",
                            "Switch off one module, confirm the alarm reaches the operations desk.",
                            "Switch the module back on, confirm the alarm clears.",
                            "Repeat for each module, one at a time.",
                            "Tell the operations desk the test is over, sign off."))),
            List.of(new Due("EQ-201", "TN-001", -4),      // overdue
                    new Due("EQ-203", "TN-003", -12),     // overdue
                    new Due("EQ-204", "TN-004", 3),
                    new Due("EQ-205", "TN-005", 7),
                    new Due("EQ-206", "TN-006", 45)),
            List.of(new Done("EQ-202", "TN-002", -1,
                    "All batteries within range. String 2 battery 7 terminal cleaned and protected.")),
            new Staff("Network Field Operations", "North Region Sites", "South Region Sites", "Central Office"));
    }
}
