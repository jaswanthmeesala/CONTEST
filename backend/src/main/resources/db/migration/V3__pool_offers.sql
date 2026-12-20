ALTER TABLE order_pool
    ADD COLUMN offers text NOT NULL DEFAULT '[]' CHECK (jsonb_typeof(offers::jsonb)='array'),
    ADD COLUMN swiggy_id varchar(96);

UPDATE order_pool SET offers = jsonb_build_array(jsonb_build_object(
    'code', 'Offer 1', 'percent', coupon_percent, 'minimumPaise', minimum_paise, 'capPaise', cap_paise
))::text WHERE coupon_percent IS NOT NULL;
