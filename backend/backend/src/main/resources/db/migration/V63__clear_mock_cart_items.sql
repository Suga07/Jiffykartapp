-- V63: Remove any cart_items referencing mock seed products
DELETE FROM cart_items
WHERE product_id IN (
    SELECT id FROM products
    WHERE name IN ('Wireless Noise-Cancelling Headphones', 'Fresh Bananas', 'Lays Classic')
);
