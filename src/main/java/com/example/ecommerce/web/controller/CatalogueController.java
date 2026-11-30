package com.example.ecommerce.web.controller;

import com.example.ecommerce.catalogue.application.ProductSearchCriteria;
import com.example.ecommerce.catalogue.application.usecase.CreateCategory;
import com.example.ecommerce.catalogue.application.usecase.CreateProduct;
import com.example.ecommerce.catalogue.application.usecase.DeactivateProduct;
import com.example.ecommerce.catalogue.application.usecase.GetProduct;
import com.example.ecommerce.catalogue.application.usecase.ListCategories;
import com.example.ecommerce.catalogue.application.usecase.ListProducts;
import com.example.ecommerce.catalogue.application.usecase.UpdateProduct;
import com.example.ecommerce.catalogue.domain.Category;
import com.example.ecommerce.catalogue.domain.Product;
import com.example.ecommerce.catalogue.domain.ProductStatus;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CategoryId;
import com.example.ecommerce.shared.domain.id.ProductId;
import com.example.ecommerce.web.dto.CatalogueResponses.CategoryResponse;
import com.example.ecommerce.web.dto.CatalogueResponses.ProductResponse;
import com.example.ecommerce.web.dto.PageDto;
import com.example.ecommerce.web.error.ApiExceptionHandler;
import com.example.ecommerce.web.error.ProblemDetails;
import com.example.ecommerce.web.security.AuthenticatedCustomer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Catalogue endpoints. Reads are anonymous; writes require the ADMIN role, which the security
 * filter chain enforces before the request reaches this class.
 */
@RestController
@RequestMapping("/api/v1")
public class CatalogueController {

    private static final int MAX_PAGE_SIZE = 100;

    private final CreateCategory createCategory;
    private final ListCategories listCategories;
    private final CreateProduct createProduct;
    private final UpdateProduct updateProduct;
    private final DeactivateProduct deactivateProduct;
    private final GetProduct getProduct;
    private final ListProducts listProducts;

    public CatalogueController(CreateCategory createCategory, ListCategories listCategories,
                               CreateProduct createProduct, UpdateProduct updateProduct,
                               DeactivateProduct deactivateProduct, GetProduct getProduct,
                               ListProducts listProducts) {
        this.createCategory = createCategory;
        this.listCategories = listCategories;
        this.createProduct = createProduct;
        this.updateProduct = updateProduct;
        this.deactivateProduct = deactivateProduct;
        this.getProduct = getProduct;
        this.listProducts = listProducts;
    }

    public record CategoryRequest(@NotBlank @Size(max = 100) String name, UUID parentId) {
    }

    public record ProductRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 4000) String description,
            @NotBlank String categoryId,
            @NotBlank String priceAmount,
            @NotBlank String currency,
            boolean published) {
    }

    @PostMapping("/categories")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createCategory(@Valid @RequestBody CategoryRequest request,
                                            HttpServletRequest servletRequest) {
        CategoryId parentId = request.parentId() == null ? null : new CategoryId(request.parentId());
        return switch (createCategory.execute(request.name(), parentId)) {
            case UseCaseResult.Success<Category> success -> ResponseEntity
                    .created(URI.create("/api/v1/categories/" + success.value().id().value()))
                    .body(CategoryResponse.from(success.value()));
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    @GetMapping("/categories")
    public ResponseEntity<?> listCategories(HttpServletRequest servletRequest) {
        return switch (listCategories.execute()) {
            case UseCaseResult.Success<List<Category>> success ->
                    ResponseEntity.ok(success.value().stream().map(CategoryResponse::from).toList());
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    @GetMapping("/categories/{categoryId}")
    public ResponseEntity<?> getCategory(@PathVariable UUID categoryId, HttpServletRequest servletRequest) {
        return switch (listCategories.one(new CategoryId(categoryId))) {
            case UseCaseResult.Success<Category> success ->
                    ResponseEntity.ok(CategoryResponse.from(success.value()));
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    @PostMapping("/products")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createProduct(@Valid @RequestBody ProductRequest request,
                                           HttpServletRequest servletRequest) {
        return switch (createProduct.execute(request.name(), request.description(),
                new CategoryId(parseUuid(request.categoryId(), "categoryId")), request.priceAmount(),
                request.currency(), request.published())) {
            case UseCaseResult.Success<Product> success -> ResponseEntity
                    .created(URI.create("/api/v1/products/" + success.value().id().value()))
                    .body(ProductResponse.from(success.value()));
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    @GetMapping("/products")
    public ResponseEntity<?> listProducts(@RequestParam(required = false) String q,
                                          @RequestParam(required = false) UUID categoryId,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size,
                                          @RequestParam(defaultValue = "createdAt,desc") String sort,
                                          Authentication authentication,
                                          HttpServletRequest servletRequest) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            return ResponseEntity.badRequest().body(ProblemDetails.validation("invalid pagination",
                    Map.of("page", "must be >= 0", "size", "must be between 1 and " + MAX_PAGE_SIZE),
                    servletRequest.getRequestURI()));
        }
        ProductSearchCriteria criteria;
        try {
            criteria = new ProductSearchCriteria(q, categoryId == null ? null : new CategoryId(categoryId),
                    parseStatus(status), page, size, parseSort(sort), isAscending(sort));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ProblemDetails.validation("invalid query parameter",
                    Map.of("sort", e.getMessage() == null ? "is invalid" : e.getMessage()),
                    servletRequest.getRequestURI()));
        }
        // Anonymous callers only ever see ACTIVE products; administrators may filter explicitly.
        if (!AuthenticatedCustomer.isAdmin(authentication) && criteria.status() == null) {
            criteria = new ProductSearchCriteria(criteria.nameContains(), criteria.categoryId(),
                    ProductStatus.ACTIVE, criteria.page(), criteria.size(), criteria.sortBy(),
                    criteria.ascending());
        }
        return switch (listProducts.execute(criteria)) {
            case UseCaseResult.Success<com.example.ecommerce.shared.application.PageResult<Product>> success ->
                    ResponseEntity.ok(PageDto.from(success.value(), ProductResponse::from));
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    @GetMapping("/products/{productId}")
    public ResponseEntity<?> getProduct(@PathVariable UUID productId, Authentication authentication,
                                        HttpServletRequest servletRequest) {
        return switch (getProduct.execute(new ProductId(productId))) {
            case UseCaseResult.Success<Product> success -> {
                Product product = success.value();
                if (!product.isPurchasable() && !AuthenticatedCustomer.isAdmin(authentication)) {
                    yield ApiExceptionHandler.fromFailure(
                            new UseCaseResult.Failure<>(ErrorCode.PRODUCT_NOT_FOUND, "product not found", Map.of()),
                            servletRequest.getRequestURI());
                }
                yield ResponseEntity.ok(ProductResponse.from(product));
            }
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    @PutMapping("/products/{productId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateProduct(@PathVariable UUID productId, @Valid @RequestBody ProductRequest request,
                                           HttpServletRequest servletRequest) {
        return switch (updateProduct.execute(new ProductId(productId), request.name(), request.description(),
                new CategoryId(parseUuid(request.categoryId(), "categoryId")), request.priceAmount(),
                request.currency(), request.published())) {
            case UseCaseResult.Success<Product> success -> ResponseEntity.ok(ProductResponse.from(success.value()));
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    @DeleteMapping("/products/{productId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deactivateProduct(@PathVariable UUID productId, HttpServletRequest servletRequest) {
        return switch (deactivateProduct.execute(new ProductId(productId))) {
            case UseCaseResult.Success<Void> ignored -> ResponseEntity.status(HttpStatus.NO_CONTENT).build();
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    private UUID parseUuid(String value, String field) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new com.example.ecommerce.shared.domain.BusinessRuleViolation(ErrorCode.VALIDATION_FAILED,
                    field + " must be a UUID");
        }
    }

    private ProductStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return ProductStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("unknown status: " + status);
        }
    }

    private ProductSearchCriteria.SortBy parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return ProductSearchCriteria.SortBy.CREATED_AT;
        }
        String field = sort.split(",")[0].trim();
        return switch (field) {
            case "name" -> ProductSearchCriteria.SortBy.NAME;
            case "price" -> ProductSearchCriteria.SortBy.PRICE;
            case "createdAt" -> ProductSearchCriteria.SortBy.CREATED_AT;
            default -> throw new IllegalArgumentException("unknown sort field: " + field);
        };
    }

    private boolean isAscending(String sort) {
        if (sort == null || sort.isBlank()) {
            return false;
        }
        String[] parts = sort.split(",");
        return parts.length > 1 && "asc".equalsIgnoreCase(parts[1].trim());
    }
}
