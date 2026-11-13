package com.torquebook.tasks;

import com.torquebook.domain.Frequency;
import java.util.List;

/**
 * The four fictional sample task cards, TC-001 to TC-004. They are fixed in the MVP.
 *
 * RULE: if any text below ever changes, the card's revision must go up, so old instructions
 * are never silently overwritten. TaskCardSeedTests pins this text; it fails if the text
 * changes while the revision stays the same.
 */
public final class SampleTaskCards {

    private SampleTaskCards() {}

    public static List<TaskCardInput> all() {
        return List.of(
            new TaskCardInput("TC-001", "Air Compressor - Monthly Inspection",
                "Model AC-200 shop air compressor", Frequency.MONTHLY, 30,
                "torque wrench, flashlight, tank pressure gauge",
                "shop rags, ISO 46 compressor oil",
                "lock out and tag out power; bleed tank pressure to zero before opening panels; hearing protection",
                List.of("Power off and lock out.",
                        "Bleed tank to zero.",
                        "Check oil level, top up if low.",
                        "Inspect drive belt for cracks or fraying.",
                        "Drain moisture from tank.",
                        "Check hoses and fittings for leaks.",
                        "Restore power, run 5 minutes, listen for unusual noise.",
                        "Record readings and sign off.")),
            new TaskCardInput("TC-002", "Backup Generator - Quarterly Load Test",
                "Model BG-50 backup generator", Frequency.QUARTERLY, 60,
                "multimeter, battery tester, fuel dipstick",
                "coolant, shop rags",
                "keep area ventilated; no open flame near fuel; wear gloves and eye protection",
                List.of("Check fuel, oil and coolant levels.",
                        "Inspect battery terminals and test charge.",
                        "Start with no load, confirm normal sound.",
                        "Apply test load, hold 20 minutes.",
                        "Record voltage and frequency every 5 minutes.",
                        "Shut down and check for leaks.",
                        "Sign off.")),
            new TaskCardInput("TC-003", "Ventilation Fan - Quarterly Belt and Bearing Check",
                "Model VF-12 exhaust fan", Frequency.QUARTERLY, 40,
                "belt tension gauge, grease gun, flashlight",
                "bearing grease, replacement belt",
                "lock out and tag out power; confirm blades have stopped before touching",
                List.of("Lock out power.",
                        "Open guard.",
                        "Inspect belt for wear, measure tension.",
                        "Grease bearings.",
                        "Spin blades by hand, check for rubbing.",
                        "Close guard, restore power.",
                        "Run 5 minutes, check vibration.",
                        "Record belt condition and sign off.")),
            new TaskCardInput("TC-004", "Hydraulic Pump - Weekly Fluid and Leak Check",
                "Model HP-7 hydraulic pump", Frequency.WEEKLY, 15,
                "flashlight, fluid sample cup",
                "hydraulic fluid, absorbent pads",
                "system depressurized before checking fittings; wear eye protection and gloves",
                List.of("Confirm pressure at zero.",
                        "Check reservoir level, top up if low.",
                        "Inspect hoses and fittings for weeping or drips.",
                        "Check fluid color for contamination.",
                        "Wipe any residue.",
                        "Record level and findings, sign off.")));
    }
}
