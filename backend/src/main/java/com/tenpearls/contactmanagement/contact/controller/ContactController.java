package com.tenpearls.contactmanagement.contact.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.tenpearls.contactmanagement.common.response.ApiResponse;
import com.tenpearls.contactmanagement.common.response.PageResponse;
import com.tenpearls.contactmanagement.contact.dto.ContactImportResponse;
import com.tenpearls.contactmanagement.contact.dto.ContactRequest;
import com.tenpearls.contactmanagement.contact.dto.ContactResponse;
import com.tenpearls.contactmanagement.contact.dto.ContactSummaryResponse;
import com.tenpearls.contactmanagement.contact.service.ContactCsvService;
import com.tenpearls.contactmanagement.contact.service.ContactService;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/contacts")
public class ContactController {

    private final ContactService contactService;
    private final ContactCsvService contactCsvService;

    public ContactController(ContactService contactService, ContactCsvService contactCsvService) {
        this.contactService = contactService;
        this.contactCsvService = contactCsvService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ContactResponse> create(Authentication authentication,
                                               @Valid @RequestBody ContactRequest request) {
        return ApiResponse.success(
                "Contact created",
                contactService.create(authentication.getName(), request)
        );
    }

    @GetMapping
    public ApiResponse<PageResponse<ContactSummaryResponse>> list(
            Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String firstName,
            @RequestParam(required = false) String lastName,
            @RequestParam(defaultValue = "lastName") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir
    ) {
        return ApiResponse.success(contactService.list(
                authentication.getName(),
                page,
                size,
                search,
                firstName,
                lastName,
                sortBy,
                sortDir
        ));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(Authentication authentication) {
        String csv = contactCsvService.exportCsv(authentication.getName());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"contacts.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ContactImportResponse> importContacts(
            Authentication authentication,
            @RequestParam("file") MultipartFile file) {
        int imported = contactCsvService.importCsv(authentication.getName(), file);
        return ApiResponse.success("Contacts imported", new ContactImportResponse(imported));
    }

    @GetMapping("/{id}")
    public ApiResponse<ContactResponse> get(Authentication authentication,
                                            @PathVariable("id") Long id) {
        return ApiResponse.success(contactService.get(authentication.getName(), id));
    }

    @PutMapping("/{id}")
    public ApiResponse<ContactResponse> update(Authentication authentication,
                                               @PathVariable("id") Long id,
                                               @Valid @RequestBody ContactRequest request) {
        return ApiResponse.success(
                "Contact updated",
                contactService.update(authentication.getName(), id, request)
        );
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Authentication authentication, @PathVariable("id") Long id) {
        contactService.delete(authentication.getName(), id);
    }
}
