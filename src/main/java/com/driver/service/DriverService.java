package com.driver.service;

import com.driver.exception.CouldNotFoundException;
import com.driver.model.Driver;
import com.driver.model.SliceDTO;
import com.driver.repository.DriverRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;


import java.util.List;
import java.util.Optional;

@Service
public class DriverService {

    private static final Logger log = LoggerFactory.getLogger(DriverService.class);

    @Autowired
    private DriverRepository driverRepository;

    @Cacheable(value = "drivers", key = "#pageable.pageNumber + ':' + #pageable.pageSize")
    public SliceDTO<Driver> getDrivers(String team, Pageable pageable) {
        log.info("Cache miss. Start querying from the database.");
        if (team == null || team.isBlank()) {
            Slice<Driver> driverSlice = driverRepository.findAllAsSlice(pageable);
            return new SliceDTO<Driver>(driverSlice.getContent(), driverSlice.getNumber(), driverSlice.getSize(), driverSlice.hasNext());
        }
        Slice<Driver> driverSlice = driverRepository.findByTeamAsSlice(team, pageable);
        return new SliceDTO<Driver>(driverSlice.getContent(), driverSlice.getNumber(), driverSlice.getSize(), driverSlice.hasNext());
    }

    @Cacheable(value = "driver", key = "#driverId")
    public Optional<Driver> getDriverById(Integer driverId) {
        log.info("Cache miss. Start querying from the database.");
        return driverRepository.findById(driverId);
    }

    public Driver saveDriver(Driver driver){
        if (driver.getName() == null || driver.getName().isBlank()
                || driver.getTeam() == null || driver.getTeam().isBlank()) {
            throw new IllegalArgumentException("Name and team are required");
        }
        return driverRepository.saveAndFlush(driver);
    }

    @CacheEvict(value = "driver", key = "#driverId")
    public void deleteDriver(Integer driverId) {
        log.info("Cache hit. Start removing from cache");
        if (!driverRepository.existsById(driverId)) {
            throw new CouldNotFoundException("Record not found");
        }
        driverRepository.deleteById(driverId);
    }
}
