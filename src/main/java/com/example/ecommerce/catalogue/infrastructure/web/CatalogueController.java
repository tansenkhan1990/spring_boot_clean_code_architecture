package com.example.ecommerce.catalogue.infrastructure.web;

import com.example.ecommerce.catalogue.application.ProductSearchCriteria;
import com.example.ecommerce.catalogue.application.usecase.CreateCategory;
import com.example.ecommerce.catalogue.application.usecase.CreateProduct;
import com.example.ecommerce.catalogue.application.usecase.DeactivateProduct;
import com.example.ecommerce.catalogue.application.usecase.GetProduct;
import com.example.ecommerce.catalogue.application.usecase.ListCategories;
import com.example.ecommerce.catalogue.application.usecase.ListProducts;
import com.example.ecommerce.catalogue.application.usecase.UpdateProduct;
import com.example.ecommerce.catalogue.domain.Product;
import com.example.ecommerce.catalogue.domain.ProductStatus;
import com.example.ecommerce.catalogue.infrastructure.web.CatalogueResponses.CategoryResponse;
import com.example.ecommerce.catalogue.infrastructure.web.CatalogueResponses.ProductResponse;
import com.example.ecommerce.shared.application.PageResult;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CategoryId;
import com.example.ecommerce.shared.domain.id.ProductId;
import com.example.ecommerce.shared.infrastructure.web.ApiResponses;
import com.example.ecommerce.shared.infrastructure.web.AuthenticatedCustomer;
import com.example.ecommerce.shared.infrastructure.web.HttpValues;
import com.example.ecommerce.shared.infrastructure.web.PageDto;
import com.example.ecommerce.shared.infrastructure.web.PageParameters;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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
import java.util.UUID;

/**
 * Catalogue endpoints. Reads are anonymous; writes require the ADMIN role, which the security
 * filter chain enforces before the request reaches this class. All HTTP mapping is delegated to
 * {@link ApiResponses} so the controller only routes and validates.
 */
@RestController
@RequestMapping("/api/v1")
public class CatalogueController {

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
        return ApiResponses.created(createCategory.execute(request.name(), parentId),
                category -> URI.create("/api/v1/categories/" + category.id().value()),
                CategoryResponse::from, servletRequest);
    }

    @GetMapping("/categories")
    public ResponseEntity<?> listCategories(HttpServletRequest servletRequest) {
        return ApiResponses.ok(listCategories.execute(),
                categories -> categories.stream().map(CategoryResponse::from).toList(), servletRequest);
    }

    @GetMapping("/categories/{categoryId}")
    public ResponseEntity<?> getCategory(@PathVariable UUID categoryId, HttpServletRequest servletRequest) {
        return ApiResponses.ok(listCategories.one(new CategoryId(categoryId)), CategoryResponse::from,
                servletRequest);
    }

    @PostMapping("/products")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createProduct(@Valid @RequestBody ProductRequest request,
                                           HttpServletRequest servletRequest) {
        return ApiResponses.created(createProduct.execute(request.name(), request.description(),
                        new CategoryId(HttpValues.uuid(request.categoryId(), "categoryId")),
                        request.priceAmount(), request.currency(), request.published()),
                product -> URI.create("/api/v1/products/" + product.id().value()),
                ProductResponse::from, servletRequest);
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
        PageParameters window = PageParameters.of(page, size);
        ProductSearchCriteria criteria = new ProductSearchCriteria(q,
                categoryId == null ? null : new CategoryId(categoryId), CatalogueHttpParameters.status(status),
                window.page(), window.size(), CatalogueHttpParameters.sortBy(sort),
                CatalogueHttpParameters.ascending(sort));
        // Non-administrators only ever see ACTIVE products, whatever status they ask for.
        if (!AuthenticatedCustomer.isAdmin(authentication)) {
            criteria = criteria.withStatus(ProductStatus.ACTIVE);
        }
        return ApiResponses.ok(listProducts.execute(criteria),
                result -> PageDto.from(result, ProductResponse::from), servletRequest);
    }

    @GetMapping("/products/{productId}")
    public ResponseEntity<?> getProduct(@PathVariable UUID productId, Authentication authentication,
                                        HttpServletRequest servletRequest) {
        UseCaseResult<Product> result = getProduct.execute(new ProductId(productId));
        if (result instanceof UseCaseResult.Success<Product> success
                && !success.value().isPurchasable() && !AuthenticatedCustomer.isAdmin(authentication)) {
            // Hide the product entirely: revealing that an inactive product exists is a data leak.
            result = UseCaseResult.fail(ErrorCode.PRODUCT_NOT_FOUND, "product not found");
        }
        return ApiResponses.ok(result, ProductResponse::from, servletRequest);
    }

    @PutMapping("/products/{productId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateProduct(@PathVariable UUID productId, @Valid @RequestBody ProductRequest request,
                                           HttpServletRequest servletRequest) {
        return ApiResponses.ok(updateProduct.execute(new ProductId(productId), request.name(),
                        request.description(), new CategoryId(HttpValues.uuid(request.categoryId(), "categoryId")),
                        request.priceAmount(), request.currency(), request.published()),
                ProductResponse::from, servletRequest);
    }

    @DeleteMapping("/products/{productId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deactivateProduct(@PathVariable UUID productId, HttpServletRequest servletRequest) {
        return ApiResponses.noContent(deactivateProduct.execute(new ProductId(productId)), servletRequest);
    }
}
