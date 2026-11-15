package com.torquebook.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.Department;
import com.torquebook.domain.Role;
import com.torquebook.domain.WorkCenter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class UserAssignmentTests {

    @Autowired AppUserRepository users;
    @Autowired BusinessRepository businesses;
    @Autowired OrgService org;

    @Test
    void demoUsersAreAssignedAsDocumented() {
        AppUser admin = users.findByUsername("demo.admin").orElseThrow();
        AppUser manager = users.findByUsername("demo.manager").orElseThrow();
        AppUser sup = users.findByUsername("demo.supervisor").orElseThrow();
        AppUser tech = users.findByUsername("demo.tech").orElseThrow();
        assertThat(admin.getDepartment()).isNull();
        assertThat(admin.getWorkCenter()).isNull();
        assertThat(manager.getDepartment().getName()).isEqualTo("Shop Floor");
        assertThat(manager.getWorkCenter()).isNull();
        assertThat(sup.getDepartment().getName()).isEqualTo("Shop Floor");
        assertThat(sup.getWorkCenter().getName()).isEqualTo("Bay A");
        assertThat(tech.getWorkCenter().getName()).isEqualTo("Bay A");
        AppUser techB = users.findByUsername("demo.tech.bayb").orElseThrow();
        AppUser techF = users.findByUsername("demo.tech.facilities").orElseThrow();
        assertThat(techB.getRole()).isEqualTo(Role.TECHNICIAN);
        assertThat(techB.getDepartment().getName()).isEqualTo("Shop Floor");
        assertThat(techB.getWorkCenter().getName()).isEqualTo("Bay B");
        assertThat(techF.getRole()).isEqualTo(Role.TECHNICIAN);
        assertThat(techF.getDepartment().getName()).isEqualTo("Facilities");
        assertThat(techF.getWorkCenter().getName()).isEqualTo("Building Systems");
    }

    @Test
    void workCenterMustBeInTheUsersDepartment() {
        Business biz = businesses.findAll().get(0);
        Department d1 = org.createDepartment(biz, "Dept One");
        Department d2 = org.createDepartment(biz, "Dept Two");
        WorkCenter wcInD2 = org.createWorkCenter(biz, d2, "WC In Two");
        assertThatThrownBy(() -> new AppUser(biz, "x", "h", "X", Role.TECHNICIAN, d1, wcInD2))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void userCannotBeAssignedToAnotherBusinessDepartment() {
        Business mine = businesses.findAll().get(0);
        Business other = businesses.save(new Business("Other Co"));
        Department foreign = org.createDepartment(other, "Foreign Dept");
        assertThatThrownBy(() -> new AppUser(mine, "x", "h", "X", Role.DEPARTMENT_MANAGER, foreign, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void userCannotBeAssignedToAnotherBusinessWorkCenter() {
        Business mine = businesses.findAll().get(0);
        Business other = businesses.save(new Business("Other Co 2"));
        Department foreignDept = org.createDepartment(other, "Foreign Dept 2");
        WorkCenter foreign = org.createWorkCenter(other, foreignDept, "Foreign WC");
        assertThatThrownBy(() -> new AppUser(mine, "x", "h", "X", Role.TECHNICIAN, null, foreign))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
