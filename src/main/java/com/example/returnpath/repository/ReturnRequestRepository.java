
package com.example.returnpath.repository;

import com.example.returnpath.entity.ReturnRequest;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReturnRequestRepository
        extends JpaRepository<ReturnRequest, Long> {

}
