-- V62: Deactivate and remove any remaining mock seed shops, products, and banners

UPDATE products
SET is_active = false,
    status = 'UNPUBLISHED',
    show_on_home = false,
    show_on_jiffy_street = false,
    show_on_jiffy_cafe = false
WHERE name IN ('Wireless Noise-Cancelling Headphones', 'Fresh Bananas', 'Lays Classic');

DELETE FROM products
WHERE name IN ('Wireless Noise-Cancelling Headphones', 'Fresh Bananas', 'Lays Classic')
  AND NOT EXISTS (SELECT 1 FROM order_items oi WHERE oi.product_id = products.id);

UPDATE shops
SET is_active = false,
    approval_status = 'REJECTED'
WHERE name IN ('TechWorld Chennai', 'Jiffy Mart');

DELETE FROM shops
WHERE name IN ('TechWorld Chennai', 'Jiffy Mart')
  AND NOT EXISTS (SELECT 1 FROM products p WHERE p.shop_id = shops.id)
  AND NOT EXISTS (SELECT 1 FROM orders o WHERE o.shop_id = shops.id);

DELETE FROM banners
WHERE title = 'Mega Sale' AND subtitle = 'Up to 50% Off';
