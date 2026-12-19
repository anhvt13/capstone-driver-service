package com.driver.service;

import com.driver.exception.CouldNotFoundException;
import com.driver.model.Driver;
import com.driver.model.SliceDTO;
import com.driver.repository.DriverRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.SliceImpl;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link DriverService}. No Spring context, so the caching annotations are inert here.
 * <p>
 * Tests tagged "defect" assert the desired behavior and fail until the referenced DEF item is fixed.
 */
@ExtendWith(MockitoExtension.class)
class DriverServiceTest {

    @Mock
    private DriverRepository driverRepository;

    @InjectMocks
    private DriverService driverService;

    private static Driver driver(Integer id, String name, String team) {
        Driver driver = new Driver();
        driver.setId(id);
        driver.setName(name);
        driver.setTeam(team);
        return driver;
    }

    private static Slice<Driver> slice(List<Driver> content, Pageable pageable, boolean hasNext) {
        return new SliceImpl<>(content, pageable, hasNext);
    }

    /** A slice whose number and size can differ from the requested Pageable. */
    @SuppressWarnings("unchecked")
    private static Slice<Driver> mockedSlice(List<Driver> content, int number, int size, boolean hasNext) {
        Slice<Driver> slice = mock(Slice.class);
        when(slice.getContent()).thenReturn(content);
        when(slice.getNumber()).thenReturn(number);
        when(slice.getSize()).thenReturn(size);
        when(slice.hasNext()).thenReturn(hasNext);
        return slice;
    }

    @Nested
    class GetDrivers {

        private final Pageable pageable = PageRequest.of(0, 10);
        private final Driver liam = driver(1, "Liam Carter", "Mercedes");
        private final Driver noah = driver(2, "Noah Brooks", "Mercedes");

        // S-01
        @Test
        void getDrivers_nullTeam_queriesAllDrivers() {
            when(driverRepository.findAllAsSlice(pageable)).thenReturn(slice(List.of(liam), pageable, false));

            driverService.getDrivers(null, pageable);

            verify(driverRepository, times(1)).findAllAsSlice(pageable);
            verify(driverRepository, never()).findByTeamAsSlice(any(), any());
        }

        // S-02
        @Test
        void getDrivers_teamGiven_queriesByTeam() {
            when(driverRepository.findByTeamAsSlice("Mercedes", pageable))
                    .thenReturn(slice(List.of(liam), pageable, false));

            driverService.getDrivers("Mercedes", pageable);

            verify(driverRepository, times(1)).findByTeamAsSlice("Mercedes", pageable);
            verify(driverRepository, never()).findAllAsSlice(any());
        }

        // S-03
        @Test
        void getDrivers_nullTeam_mapsSliceFieldsIntoDto() {
            Slice<Driver> repositorySlice = mockedSlice(List.of(liam, noah), 2, 5, true);
            when(driverRepository.findAllAsSlice(pageable)).thenReturn(repositorySlice);

            SliceDTO<Driver> result = driverService.getDrivers(null, pageable);

            assertThat(result.getContent()).containsExactly(liam, noah);
            assertThat(result.getPage()).isEqualTo(2);
            assertThat(result.getSize()).isEqualTo(5);
            assertThat(result.isHasNext()).isTrue();
        }

        // S-04
        @Test
        void getDrivers_teamGiven_mapsSliceFieldsIntoDto() {
            Slice<Driver> repositorySlice = mockedSlice(List.of(liam, noah), 4, 7, true);
            when(driverRepository.findByTeamAsSlice("Mercedes", pageable)).thenReturn(repositorySlice);

            SliceDTO<Driver> result = driverService.getDrivers("Mercedes", pageable);

            assertThat(result.getContent()).containsExactly(liam, noah);
            assertThat(result.getPage()).isEqualTo(4);
            assertThat(result.getSize()).isEqualTo(7);
            assertThat(result.isHasNext()).isTrue();
        }

        // S-05
        @Test
        void getDrivers_moreResultsAvailable_propagatesHasNext() {
            Pageable onePerPage = PageRequest.of(0, 1);
            when(driverRepository.findAllAsSlice(onePerPage)).thenReturn(slice(List.of(liam), onePerPage, true));

            SliceDTO<Driver> result = driverService.getDrivers(null, onePerPage);

            assertThat(result.isHasNext()).isTrue();
        }

        // S-06
        @Test
        void getDrivers_emptySlice_returnsEmptyContentWithoutNext() {
            when(driverRepository.findAllAsSlice(pageable)).thenReturn(slice(List.of(), pageable, false));

            SliceDTO<Driver> result = driverService.getDrivers(null, pageable);

            assertThat(result.getContent()).isEmpty();
            assertThat(result.isHasNext()).isFalse();
        }

        // S-07
        @Test
        void getDrivers_laterPage_reportsRequestedPageAndSize() {
            Pageable fourthPage = PageRequest.of(3, 20);
            when(driverRepository.findAllAsSlice(fourthPage)).thenReturn(slice(List.of(liam), fourthPage, false));

            SliceDTO<Driver> result = driverService.getDrivers(null, fourthPage);

            assertThat(result.getPage()).isEqualTo(3);
            assertThat(result.getSize()).isEqualTo(20);
        }

        // S-08
        @Test
        void getDrivers_multipleDrivers_preservesRepositoryOrder() {
            Driver zoe = driver(3, "Zoe Adams", "Ferrari");
            Driver ava = driver(1, "Ava Bennett", "McLaren");
            Driver max = driver(2, "Max Turner", "Williams");
            when(driverRepository.findAllAsSlice(pageable))
                    .thenReturn(slice(List.of(zoe, ava, max), pageable, false));

            SliceDTO<Driver> result = driverService.getDrivers(null, pageable);

            assertThat(result.getContent()).containsExactly(zoe, ava, max);
        }

        // S-09
        @Test
        @Tag("defect")
        void getDrivers_emptyTeam_isTreatedAsNoFilter() {
            // Lenient: only one of the two queries runs, depending on whether DEF-04 is fixed.
            lenient().when(driverRepository.findAllAsSlice(pageable))
                    .thenReturn(slice(List.of(liam), pageable, false));
            lenient().when(driverRepository.findByTeamAsSlice("", pageable))
                    .thenReturn(slice(List.of(), pageable, false));

            driverService.getDrivers("", pageable);

            verify(driverRepository, never()
                    .description("DEF-04: empty team must mean no filter, but findByTeamAsSlice was called"))
                    .findByTeamAsSlice(any(), any());
            verify(driverRepository, times(1)
                    .description("DEF-04: empty team must mean no filter, so findAllAsSlice must be called"))
                    .findAllAsSlice(pageable);
        }

        // S-10
        @Test
        void getDrivers_lowercaseTeam_passesTeamUnchanged() {
            when(driverRepository.findByTeamAsSlice("mercedes", pageable))
                    .thenReturn(slice(List.of(), pageable, false));

            driverService.getDrivers("mercedes", pageable);

            verify(driverRepository).findByTeamAsSlice("mercedes", pageable);
        }

        // S-11
        @Test
        void getDrivers_repositoryThrows_propagatesSameException() {
            RuntimeException failure = new DataAccessResourceFailureException("database unavailable");
            when(driverRepository.findAllAsSlice(pageable)).thenThrow(failure);

            assertThatThrownBy(() -> driverService.getDrivers(null, pageable)).isSameAs(failure);
        }
    }

    @Nested
    class GetDriverById {

        // S-12
        @Test
        void getDriverById_existingId_returnsDriver() {
            Optional<Driver> found = Optional.of(driver(1, "Liam Carter", "Mercedes"));
            when(driverRepository.findById(1)).thenReturn(found);

            Optional<Driver> result = driverService.getDriverById(1);

            assertThat(result).isSameAs(found);
            verify(driverRepository, times(1)).findById(1);
        }

        // S-13
        @Test
        void getDriverById_missingId_returnsEmpty() {
            when(driverRepository.findById(99)).thenReturn(Optional.empty());

            Optional<Driver> result = driverService.getDriverById(99);

            assertThat(result).isEmpty();
        }

        // S-14
        @Test
        void getDriverById_repositoryThrows_propagatesSameException() {
            RuntimeException failure = new DataAccessResourceFailureException("database unavailable");
            when(driverRepository.findById(1)).thenThrow(failure);

            assertThatThrownBy(() -> driverService.getDriverById(1)).isSameAs(failure);
        }
    }

    @Nested
    class SaveDriver {

        // S-15
        @Test
        void saveDriver_validDriver_savesAndFlushesSameInstance() {
            Driver newDriver = driver(null, "Liam Carter", "Mercedes");
            when(driverRepository.saveAndFlush(newDriver)).thenReturn(newDriver);

            driverService.saveDriver(newDriver);

            verify(driverRepository, times(1)).saveAndFlush(same(newDriver));
            verify(driverRepository, never()).save(any());
        }

        // S-16
        @Test
        void saveDriver_validDriver_returnsPersistedDriver() {
            Driver newDriver = driver(null, "Liam Carter", "Mercedes");
            Driver persisted = driver(42, "Liam Carter", "Mercedes");
            when(driverRepository.saveAndFlush(newDriver)).thenReturn(persisted);

            Driver result = driverService.saveDriver(newDriver);

            assertThat(result).isSameAs(persisted);
            assertThat(result.getId()).isEqualTo(42);
        }

        // S-17
        @Test
        @Tag("defect")
        void saveDriver_nullNameAndTeam_isRejected() {
            Driver invalid = driver(null, null, null);
            // Lenient: a fixed service must not reach either of these.
            lenient().when(driverRepository.saveAndFlush(any())).thenReturn(invalid);
            lenient().when(driverRepository.save(any())).thenReturn(invalid);

            Throwable thrown = catchThrowable(() -> driverService.saveDriver(invalid));

            assertThat(thrown)
                    .as("DEF-05: a driver with null name and team must be rejected with an exception")
                    .isNotNull();
            verify(driverRepository, never()).saveAndFlush(any());
            verify(driverRepository, never()).save(any());
        }

        // Not in the spec: the remaining blank and null conditions of the S-17 (DEF-05) check.
        @ParameterizedTest(name = "name=''{0}'', team=''{1}''")
        @CsvSource(nullValues = "null", ignoreLeadingAndTrailingWhitespace = false, value = {
                "'   ',Mercedes",
                "Liam Carter,null",
                "Liam Carter,'   '"
        })
        void saveDriver_blankNameOrMissingTeam_isRejected(String name, String team) {
            Driver invalid = driver(null, name, team);

            assertThatThrownBy(() -> driverService.saveDriver(invalid))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Name and team are required");
            verify(driverRepository, never()).saveAndFlush(any());
        }

        // S-18
        @Test
        void saveDriver_integrityViolation_propagatesSameException() {
            Driver newDriver = driver(null, "Liam Carter", "Mercedes");
            DataIntegrityViolationException failure = new DataIntegrityViolationException("constraint violated");
            when(driverRepository.saveAndFlush(newDriver)).thenThrow(failure);

            assertThatThrownBy(() -> driverService.saveDriver(newDriver)).isSameAs(failure);
        }
    }

    @Nested
    class DeleteDriver {

        // S-19
        @Test
        void deleteDriver_existingId_deletesById() {
            // Lenient: keeps the id "existing" however the service checks for it.
            lenient().when(driverRepository.existsById(1)).thenReturn(true);
            lenient().when(driverRepository.findById(1))
                    .thenReturn(Optional.of(driver(1, "Liam Carter", "Mercedes")));

            driverService.deleteDriver(1);

            verify(driverRepository, times(1)).deleteById(1);
        }

        // S-20
        @Test
        @Tag("defect")
        void deleteDriver_missingId_throwsCouldNotFound() {
            // Lenient: covers either existence check. deleteById is left as a no-op, which is what
            // Spring Data JPA 3.x does for a missing id.
            lenient().when(driverRepository.existsById(99)).thenReturn(false);
            lenient().when(driverRepository.findById(99)).thenReturn(Optional.empty());

            Throwable thrown = catchThrowable(() -> driverService.deleteDriver(99));

            assertThat(thrown)
                    .as("DEF-06: deleting a missing id must throw CouldNotFoundException")
                    .isInstanceOf(CouldNotFoundException.class);
        }
    }
}
