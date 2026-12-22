package com.torquebook;

import static org.assertj.core.api.Assertions.assertThat;

import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.DepartmentRepository;
import com.torquebook.domain.EquipmentRepository;
import com.torquebook.domain.MaintenanceRecordRepository;
import com.torquebook.domain.MaintenanceTaskRepository;
import com.torquebook.domain.TaskCardRepository;
import com.torquebook.domain.WorkCenterRepository;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collection;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Guards the rule "no query loads a whole table into memory": every method we declare on a
 * repository that returns many rows must take a Pageable, which becomes LIMIT/OFFSET in SQL.
 * (The methods inherited from JpaRepository, such as findAll(), are not used by the app.)
 */
class RepositoryBoundsTests {

    @ParameterizedTest
    @ValueSource(classes = {AppUserRepository.class, BusinessRepository.class,
            DepartmentRepository.class, WorkCenterRepository.class, EquipmentRepository.class,
            TaskCardRepository.class, MaintenanceTaskRepository.class, MaintenanceRecordRepository.class,
            com.torquebook.domain.TaskCardRevisionRepository.class,
            com.torquebook.domain.AuditEventRepository.class,
            com.torquebook.domain.CalcEntryRepository.class})
    void everyListMethodIsBounded(Class<?> repository) {
        for (Method m : repository.getDeclaredMethods()) {
            Class<?> returns = m.getReturnType();
            boolean manyRows = Collection.class.isAssignableFrom(returns)
                    || Iterable.class.isAssignableFrom(returns)
                    || Page.class.isAssignableFrom(returns)
                    || Stream.class.isAssignableFrom(returns);
            if (manyRows) {
                assertThat(Arrays.asList(m.getParameterTypes()))
                        .as("%s.%s must take a Pageable", repository.getSimpleName(), m.getName())
                        .contains(Pageable.class);
            }
        }
    }
}
