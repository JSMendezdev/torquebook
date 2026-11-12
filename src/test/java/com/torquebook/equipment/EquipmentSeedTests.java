package com.torquebook.equipment;

import static org.assertj.core.api.Assertions.assertThat;

import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.EquipmentRepository;
import com.torquebook.domain.EquipmentStatus;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** The four fictional demo machines that match sample task cards TC-001 to TC-004. */
@SpringBootTest
@Transactional
class EquipmentSeedTests {

    @Autowired EquipmentRepository equipment;
    @Autowired AppUserRepository users;

    @ParameterizedTest
    @CsvSource({
        "eq-001, Shop Air Compressor, AC-200, Bay A, Shop Floor",
        "eq-002, Backup Generator, BG-50, Building Systems, Facilities",
        "eq-003, Ventilation Fan, VF-12, Building Systems, Facilities",
        "eq-004, Hydraulic Pump, HP-7, Bay B, Shop Floor"
    })
    void demoMachineIsSeeded(String codeKey, String name, String model, String workCenter, String department) {
        Business demo = users.findByUsername("demo.admin").orElseThrow().getBusiness();
        Equipment e = equipment.findByBusinessAndCodeKey(demo, codeKey).orElseThrow();
        assertThat(e.getName()).isEqualTo(name);
        assertThat(e.getModel()).isEqualTo(model);
        assertThat(e.getWorkCenter().getName()).isEqualTo(workCenter);
        assertThat(e.getWorkCenter().getDepartment().getName()).isEqualTo(department);
        assertThat(e.getStatus()).isEqualTo(EquipmentStatus.ACTIVE);
    }
}
