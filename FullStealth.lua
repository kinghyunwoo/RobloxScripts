--========================================================
-- KINGHYUNWOO | FULL STEALTH GUI
-- NEON PURPLE + PINK EDITION
-- MINIMIZE / RESTORE / CLOSE / DRAG
-- MOBILE TOUCH + PC MOUSE SUPPORT
--
-- CLIENT-SIDE VISUAL ONLY:
-- Other players will NOT see this transparency.
-- Server-side visibility requires support from the game.
--========================================================

local Players = game:GetService("Players")
local UserInputService = game:GetService("UserInputService")

local Player = Players.LocalPlayer
local PlayerGui = Player:WaitForChild("PlayerGui")

local GUI_NAME = "kinghyunwoo"

-- Remove previous copy
local old = PlayerGui:FindFirstChild(GUI_NAME)
if old then
    old:Destroy()
end

local enabled = false
local minimized = false
local saved = {}
local connections = {}
local characterConnection
local descendantConnection

local BG = Color3.fromRGB(17, 10, 27)
local PANEL = Color3.fromRGB(29, 16, 43)
local PURPLE = Color3.fromRGB(115, 45, 170)
local PINK = Color3.fromRGB(255, 65, 190)
local WHITE = Color3.fromRGB(255, 240, 255)

local function trackConnection(connection)
    table.insert(connections, connection)
    return connection
end

local function setObjectHidden(obj)
    if obj:IsA("BasePart") then
        if saved[obj] == nil then
            saved[obj] = {
                kind = "part",
                value = obj.LocalTransparencyModifier
            }
        end
        obj.LocalTransparencyModifier = 1

    elseif obj:IsA("Decal") or obj:IsA("Texture") then
        if saved[obj] == nil then
            saved[obj] = {
                kind = "decal",
                value = obj.Transparency
            }
        end
        obj.Transparency = 1
    end
end

local function restoreAppearance()
    for obj, data in pairs(saved) do
        if obj and obj.Parent then
            pcall(function()
                if data.kind == "part" then
                    obj.LocalTransparencyModifier = data.value
                else
                    obj.Transparency = data.value
                end
            end)
        end
    end
    table.clear(saved)
end

local function applyStealth(character)
    if not enabled or not character then
        return
    end

    restoreAppearance()

    for _, obj in ipairs(character:GetDescendants()) do
        setObjectHidden(obj)
    end

    if descendantConnection then
        descendantConnection:Disconnect()
        descendantConnection = nil
    end

    descendantConnection = character.DescendantAdded:Connect(function(obj)
        if enabled then
            task.defer(function()
                if enabled and obj.Parent then
                    setObjectHidden(obj)
                end
            end)
        end
    end)
end

local function setStealth(value)
    enabled = value

    if enabled then
        applyStealth(Player.Character)
    else
        if descendantConnection then
            descendantConnection:Disconnect()
            descendantConnection = nil
        end
        restoreAppearance()
    end
end

--========================================================
-- GUI ROOT
--========================================================

local GUI = Instance.new("ScreenGui")
GUI.Name = GUI_NAME
GUI.ResetOnSpawn = false
GUI.ZIndexBehavior = Enum.ZIndexBehavior.Sibling
GUI.Parent = PlayerGui

local Main = Instance.new("Frame")
Main.Name = "Main"
Main.Size = UDim2.fromOffset(300, 205)
Main.Position = UDim2.new(0.5, -150, 0.5, -102)
Main.BackgroundColor3 = BG
Main.BorderSizePixel = 0
Main.Active = true
Main.Parent = GUI

local mainCorner = Instance.new("UICorner")
mainCorner.CornerRadius = UDim.new(0, 12)
mainCorner.Parent = Main

local Stroke = Instance.new("UIStroke")
Stroke.Color = PURPLE
Stroke.Thickness = 2
Stroke.Parent = Main

--========================================================
-- HEADER
--========================================================

local Header = Instance.new("Frame")
Header.Name = "Header"
Header.Size = UDim2.new(1, 0, 0, 43)
Header.BackgroundColor3 = PANEL
Header.BorderSizePixel = 0
Header.Active = true
Header.Parent = Main

local headerCorner = Instance.new("UICorner")
headerCorner.CornerRadius = UDim.new(0, 10)
headerCorner.Parent = Header

local Title = Instance.new("TextLabel")
Title.Size = UDim2.new(1, -105, 1, 0)
Title.Position = UDim2.fromOffset(12, 0)
Title.BackgroundTransparency = 1
Title.Text = "kinghyunwoo | STEALTH"
Title.TextColor3 = PINK
Title.TextSize = 15
Title.Font = Enum.Font.GothamBold
Title.TextXAlignment = Enum.TextXAlignment.Left
Title.Parent = Header

local function makeButton(name, text, position, color)
    local button = Instance.new("TextButton")
    button.Name = name
    button.Size = UDim2.fromOffset(30, 28)
    button.Position = position
    button.BackgroundColor3 = color or PURPLE
    button.Text = text
    button.TextColor3 = WHITE
    button.TextSize = 17
    button.Font = Enum.Font.GothamBold
    button.BorderSizePixel = 0
    button.Parent = Header

    local corner = Instance.new("UICorner")
    corner.CornerRadius = UDim.new(0, 6)
    corner.Parent = button

    return button
end

local Minimize = makeButton(
    "Minimize",
    "ㅡ",
    UDim2.new(1, -72, 0, 7)
)

local Close = makeButton(
    "Close",
    "X",
    UDim2.new(1, -36, 0, 7),
    Color3.fromRGB(170, 35, 105)
)

--========================================================
-- CONTENT
--========================================================

local Subtitle = Instance.new("TextLabel")
Subtitle.Size = UDim2.new(1, -24, 0, 25)
Subtitle.Position = UDim2.fromOffset(14, 55)
Subtitle.BackgroundTransparency = 1
Subtitle.Text = "FULL INVISIBILITY CONTROL"
Subtitle.TextColor3 = WHITE
Subtitle.TextSize = 14
Subtitle.Font = Enum.Font.GothamBold
Subtitle.TextXAlignment = Enum.TextXAlignment.Left
Subtitle.Parent = Main

local Status = Instance.new("TextLabel")
Status.Size = UDim2.new(1, -24, 0, 24)
Status.Position = UDim2.fromOffset(14, 86)
Status.BackgroundTransparency = 1
Status.Text = "STATUS : VISIBLE  |  LOCAL ONLY"
Status.TextColor3 = PINK
Status.TextSize = 13
Status.Font = Enum.Font.Gotham
Status.TextXAlignment = Enum.TextXAlignment.Left
Status.Parent = Main

local Toggle = Instance.new("TextButton")
Toggle.Size = UDim2.new(1, -24, 0, 43)
Toggle.Position = UDim2.fromOffset(12, 122)
Toggle.BackgroundColor3 = PURPLE
Toggle.BorderSizePixel = 0
Toggle.Text = "STEALTH : OFF"
Toggle.TextColor3 = WHITE
Toggle.TextSize = 16
Toggle.Font = Enum.Font.GothamBold
Toggle.Parent = Main

local toggleCorner = Instance.new("UICorner")
toggleCorner.CornerRadius = UDim.new(0, 8)
toggleCorner.Parent = Toggle

local Footer = Instance.new("TextLabel")
Footer.Size = UDim2.new(1, -24, 0, 18)
Footer.Position = UDim2.fromOffset(12, 173)
Footer.BackgroundTransparency = 1
Footer.Text = "NEON PURPLE + PINK  •  MOBILE + PC"
Footer.TextColor3 = Color3.fromRGB(180, 140, 200)
Footer.TextSize = 10
Footer.Font = Enum.Font.Gotham
Footer.Parent = Main

local function refreshUI()
    if enabled then
        Toggle.Text = "STEALTH : ON"
        Toggle.BackgroundColor3 = PINK
        Status.Text = "STATUS : INVISIBLE  |  LOCAL ONLY"
    else
        Toggle.Text = "STEALTH : OFF"
        Toggle.BackgroundColor3 = PURPLE
        Status.Text = "STATUS : VISIBLE"
    end
end

trackConnection(Toggle.Activated:Connect(function()
    setStealth(not enabled)
    refreshUI()
end))

--========================================================
-- MINIMIZE / RESTORE
--========================================================

trackConnection(Minimize.Activated:Connect(function()
    minimized = not minimized

    Subtitle.Visible = not minimized
    Status.Visible = not minimized
    Toggle.Visible = not minimized
    Footer.Visible = not minimized

    Main.Size = minimized
        and UDim2.fromOffset(300, 43)
        or UDim2.fromOffset(300, 205)

    Minimize.Text = minimized and "+" or "ㅡ"
end))

--========================================================
-- DRAG: MOUSE + TOUCH
--========================================================

local dragging = false
local dragInput
local dragStart
local startPosition

trackConnection(Header.InputBegan:Connect(function(input)
    if input.UserInputType == Enum.UserInputType.MouseButton1
        or input.UserInputType == Enum.UserInputType.Touch then

        dragging = true
        dragStart = input.Position
        startPosition = Main.Position

        input.Changed:Connect(function()
            if input.UserInputState == Enum.UserInputState.End then
                dragging = false
            end
        end)
    end
end))

trackConnection(Header.InputChanged:Connect(function(input)
    if input.UserInputType == Enum.UserInputType.MouseMovement
        or input.UserInputType == Enum.UserInputType.Touch then
        dragInput = input
    end
end))

trackConnection(UserInputService.InputChanged:Connect(function(input)
    if dragging and (
        input.UserInputType == Enum.UserInputType.MouseMovement
        or input == dragInput
    ) then
        local delta = input.Position - dragStart

        Main.Position = UDim2.new(
            startPosition.X.Scale,
            startPosition.X.Offset + delta.X,
            startPosition.Y.Scale,
            startPosition.Y.Offset + delta.Y
        )
    end
end))

--========================================================
-- RESPAWN SUPPORT
--========================================================

characterConnection = Player.CharacterAdded:Connect(function(character)
    task.wait(0.75)
    if enabled then
        applyStealth(character)
    end
end)

--========================================================
-- CLOSE / CLEANUP
--========================================================

local function cleanup()
    enabled = false
    restoreAppearance()

    if descendantConnection then
        descendantConnection:Disconnect()
        descendantConnection = nil
    end

    if characterConnection then
        characterConnection:Disconnect()
        characterConnection = nil
    end

    for _, connection in ipairs(connections) do
        pcall(function()
            connection:Disconnect()
        end)
    end

    table.clear(connections)
    GUI:Destroy()
end

trackConnection(Close.Activated:Connect(cleanup))

refreshUI()

print("KINGHYUNWOO FULL STEALTH GUI LOADED")
