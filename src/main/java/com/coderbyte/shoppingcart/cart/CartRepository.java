package com.coderbyte.shoppingcart.cart;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

@Repository
public class CartRepository {

    private final JdbcTemplate jdbcTemplate;

    public CartRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<CartItem> findAll() {
        return jdbcTemplate.query("""
                SELECT sku, name, unit_price, quantity
                FROM cart_items
                ORDER BY sku
                """, this::mapRow);
    }

    public Optional<CartItem> findBySku(String sku) {
        return jdbcTemplate.query("""
                        SELECT sku, name, unit_price, quantity
                        FROM cart_items
                        WHERE sku = ?
                        """, this::mapRow, sku)
                .stream()
                .findFirst();
    }

    public void save(CartItem item) {
        int changed = jdbcTemplate.update("""
                        UPDATE cart_items
                        SET name = ?, unit_price = ?, quantity = ?
                        WHERE sku = ?
                        """,
                item.name(), item.unitPrice(), item.quantity(), item.sku());

        if (changed == 0) {
            jdbcTemplate.update("""
                            INSERT INTO cart_items (sku, name, unit_price, quantity)
                            VALUES (?, ?, ?, ?)
                            """,
                    item.sku(), item.name(), item.unitPrice(), item.quantity());
        }
    }

    public boolean deleteBySku(String sku) {
        return jdbcTemplate.update("DELETE FROM cart_items WHERE sku = ?", sku) == 1;
    }

    private CartItem mapRow(ResultSet rs, int rowNumber) throws SQLException {
        return new CartItem(
                rs.getString("sku"),
                rs.getString("name"),
                rs.getBigDecimal("unit_price"),
                rs.getInt("quantity")
        );
    }
}
