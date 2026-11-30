
package com.example.returnpath.service;

import com.example.returnpath.entity.ReturnRequest;
import com.example.returnpath.repository.ReturnRequestRepository;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ReturnService {

    private final ReturnRequestRepository returnRequestRepository;

    public ReturnService(ReturnRequestRepository returnRequestRepository) {
        this.returnRequestRepository = returnRequestRepository;
    }

    // 1. Register a Product Return
    public ReturnRequest registerReturn(ReturnRequest returnRequest) {

        returnRequest.setStatus("REGISTERED");

        return returnRequestRepository.save(returnRequest);
    }

    // 2. Get All Returns
    public List<ReturnRequest> getAllReturns() {

        return returnRequestRepository.findAll();
    }

    // 3. Get Return By ID
    public ReturnRequest getReturnById(Long id) {

        return returnRequestRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Return not found with ID: " + id));
    }

    // 4. Update Return Status
    public ReturnRequest updateStatus(Long id, String status) {

        ReturnRequest returnRequest = getReturnById(id);

        returnRequest.setStatus(status);

        return returnRequestRepository.save(returnRequest);
    }

    // 5. Delete a Return
    public void deleteReturn(Long id) {

        ReturnRequest returnRequest = getReturnById(id);

        returnRequestRepository.delete(returnRequest);
    }
}
