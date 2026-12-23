-- Newest-first listing for the supervisor review page
CREATE INDEX idx_incidents_reported_at ON incidents (reported_at);

-- Starter choices for the report form. Admins will be able to manage these later.
INSERT INTO locations (name, building, floor) VALUES
    ('Main Entrance',   'Building A', 'G'),
    ('Lobby',           'Building A', 'G'),
    ('Office Floor 2',  'Building A', '2'),
    ('Parking Garage',  'Garage',     'P1'),
    ('Loading Dock',    'Building B', 'G'),
    ('Warehouse',       'Building B', 'G'),
    ('Perimeter Fence', NULL,         NULL);

INSERT INTO incident_types (name, description) VALUES
    ('Theft',               'Property stolen or missing'),
    ('Trespassing',         'Unauthorized person on site'),
    ('Vandalism',           'Damage to property'),
    ('Suspicious Activity', 'Behaviour that seems out of place'),
    ('Medical Emergency',   'Injury or illness needing attention'),
    ('Fire / Alarm',        'Fire, smoke or alarm activation'),
    ('Safety Hazard',       'Spill, broken equipment or other hazard'),
    ('Other',               'Anything that does not fit the above');
