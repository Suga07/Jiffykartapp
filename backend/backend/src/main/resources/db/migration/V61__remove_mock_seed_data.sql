-- V61: Remove seeded mock shops, products, and banners (preserving any referenced by orders)

DELETE FROM products
WHERE name IN ('Wireless Noise-Cancelling Headphones', 'Fresh Bananas', 'Lays Classic')
  AND NOT EXISTS (SELECT 1 FROM order_items oi WHERE oi.product_id = products.id);

DELETE FROM shops
WHERE name IN ('TechWorld Chennai', 'Jiffy Mart')
  AND NOT EXISTS (SELECT 1 FROM products p WHERE p.shop_id = shops.id)
  AND NOT EXISTS (SELECT 1 FROM orders o WHERE o.shop_id = shops.id);

DELETE FROM banners
WHERE title = 'Mega Sale' AND subtitle = 'Up to 50% Off';
