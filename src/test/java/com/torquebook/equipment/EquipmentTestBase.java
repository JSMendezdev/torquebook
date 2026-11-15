package com.torquebook.equipment;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.EquipmentRepository;
import com.torquebook.domain.MaintenanceTaskRepository;
import com.torquebook.domain.Role;
import com.torquebook.domain.WorkCenter;
import com.torquebook.domain.WorkCenterRepository;
import com.torquebook.org.NameRules;
import com.torquebook.org.OrgService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Shared data for the equipment page tests. Rolled back after each test.
 *
 * Seeded demo business: Shop Floor (Bay A, Bay B) and Facilities (Building Systems).
 *   EQ-001 Shop Air Compressor -> Bay A          EQ-004 Hydraulic Pump   -> Bay B
 *   EQ-002 Backup Generator    -> Building Sys.  EQ-003 Ventilation Fan  -> Building Sys.
 * Users: admin (no assignment), manager (Shop Floor), supervisor and tech (Shop Floor / Bay A).
 *   Also seeded: demo.tech.bayb (Bay B) and demo.tech.facilities (Building Systems).
 * Each test also gets a second business with one machine ("Foreign Lathe", FX-001), which
 * nobody in the demo business may ever see or touch.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public abstract class EquipmentTestBase {

    @Autowired protected MockMvc mvc;
    @Autowired protected EquipmentService service;
    @Autowired protected EquipmentRepository equipment;
    @Autowired protected AppUserRepository users;
    @Autowired protected BusinessRepository businesses;
    @Autowired protected DepartmentRepository departments;
    @Autowired protected WorkCenterRepository workCenters;
    @Autowired protected OrgService org;
    @Autowired protected MaintenanceTaskRepository maintenanceTasks;

    protected AppUser admin, manager, supervisor, tech;
    protected Business demo, otherBusiness;
    protected WorkCenter bayA, bayB, building, foreignWc;
    protected Equipment compressor, generator, fan, pump, foreignLathe;

    @BeforeEach
    protected void loadSharedData() {
        // The demo seeder adds sample tasks. Remove them so each test controls its own tasks
        // (an open task would, correctly, block moving a machine). Rolled back with the test.
        maintenanceTasks.deleteAllInBatch();
        admin = users.findByUsername("demo.admin").orElseThrow();
        manager = users.findByUsername("demo.manager").orElseThrow();
        supervisor = users.findByUsername("demo.supervisor").orElseThrow();
        tech = users.findByUsername("demo.tech").orElseThrow();
        demo = admin.getBusiness();
        bayA = wc("Bay A");
        bayB = wc("Bay B");
        building = wc("Building Systems");
        compressor = byCode("eq-001");
        generator = byCode("eq-002");
        fan = byCode("eq-003");
        pump = byCode("eq-004");

        otherBusiness = businesses.save(new Business("Other Co"));
        Department foreignDept = org.createDepartment(otherBusiness, "Foreign Dept");
        foreignWc = org.createWorkCenter(otherBusiness, foreignDept, "Foreign WC");
        users.save(new AppUser(otherBusiness, "foreign.admin", "h", "Foreign Admin", Role.ADMINISTRATOR));
        foreignLathe = equipment.saveAndFlush(
                new Equipment(otherBusiness, foreignWc, "Foreign Lathe", "FX-001", null, null, null));
    }

    protected WorkCenter wc(String name) {
        return workCenters.findByBusinessAndNameKey(demo, NameRules.key(name)).orElseThrow();
    }

    protected Equipment byCode(String codeKey) {
        return equipment.findByBusinessAndCodeKey(demo, codeKey).orElseThrow();
    }

    /** Adds a machine straight to the database (no caller, no rules) for list and scope tests. */
    protected Equipment add(WorkCenter workCenter, String name, String code) {
        return equipment.saveAndFlush(
                new Equipment(workCenter.getBusiness(), workCenter, name, code, null, null, null));
    }
}
