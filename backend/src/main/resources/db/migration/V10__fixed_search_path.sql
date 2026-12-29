-- The function only raises an error. A fixed path means nobody can make it find other objects.
ALTER FUNCTION reject_change() SET search_path = '';
