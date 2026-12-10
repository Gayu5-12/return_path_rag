
package com.example.returnpath.controllers;

import com.example.returnpath.entity.ReturnRequest;
import com.example.returnpath.service.ReturnService;

import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@CrossOrigin(origins = "http://localhost:3000")
@RequestMapping("/api/returns")
public class ReturnController {

    // Keep your existing methods here

    private final ReturnService returnService;

    public ReturnController(ReturnService returnService) {
        this.returnService = returnService;
    }

    // 1. Register a Product Return
    @PostMapping
    public ReturnRequest registerReturn(@RequestBody ReturnRequest returnRequest) {
        return returnService.registerReturn(returnRequest);
    }

    // 2. Get All Returns
    @GetMapping
    public List<ReturnRequest> getAllReturns() {
        return returnService.getAllReturns();
    }

    // 3. Get Return By ID
    @GetMapping("/{id}")
    public ReturnRequest getReturnById(@PathVariable Long id) {
        return returnService.getReturnById(id);
    }

    // 4. Update Return Status
    @PutMapping("/{id}/status")
    public ReturnRequest updateStatus(
            @PathVariable Long id,
            @RequestParam String status) {

        return returnService.updateStatus(id, status);
    }

    // 5. Delete a Return
    @DeleteMapping("/{id}")
    public String deleteReturn(@PathVariable Long id) {
        returnService.deleteReturn(id);
        return "Return deleted successfully!";
    }
}
